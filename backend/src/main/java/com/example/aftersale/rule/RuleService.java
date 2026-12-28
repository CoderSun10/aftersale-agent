package com.example.aftersale.rule;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.aftersale.agent.OpenAiClient;
import com.example.aftersale.agent.OpenAiException;
import com.example.aftersale.auth.AuthContext;
import com.example.aftersale.common.BusinessException;
import com.example.aftersale.common.PageResult;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class RuleService {
    private static final Set<String> RULE_STATUSES = Set.of("ENABLED", "DISABLED");

    private final RuleDocMapper ruleMapper;
    private final RuleSegmentMapper segmentMapper;
    private final OpenAiClient openAiClient;
    private final ObjectMapper objectMapper;

    public RuleService(RuleDocMapper ruleMapper, RuleSegmentMapper segmentMapper,
                       OpenAiClient openAiClient, ObjectMapper objectMapper) {
        this.ruleMapper = ruleMapper;
        this.segmentMapper = segmentMapper;
        this.openAiClient = openAiClient;
        this.objectMapper = objectMapper;
    }

    public PageResult<RuleDtos.RuleView> list(int page, int size, String title, String status) {
        LambdaQueryWrapper<RuleDoc> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(title)) {
            wrapper.like(RuleDoc::getTitle, title.trim());
        }
        if (StringUtils.hasText(status)) {
            validateStatus(status);
            wrapper.eq(RuleDoc::getStatus, status);
        }
        wrapper.orderByDesc(RuleDoc::getId);
        Page<RuleDoc> result = ruleMapper.selectPage(new Page<>(page, size), wrapper);
        List<RuleDtos.RuleView> records = result.getRecords().stream()
                .map(rule -> toView(rule, currentSegments(rule.getId()), false))
                .toList();
        return new PageResult<>(records, result.getTotal(), page, size);
    }

    @Transactional
    public RuleDtos.RuleView create(RuleDtos.RuleRequest request) {
        validateRequest(request);
        RuleDoc rule = new RuleDoc();
        rule.setTitle(request.title().trim());
        rule.setContent(request.content().trim());
        rule.setStatus(request.status());
        rule.setCreatedBy(AuthContext.get().id());
        rule.setCreatedAt(LocalDateTime.now());
        rule.setUpdatedAt(LocalDateTime.now());
        ruleMapper.insert(rule);
        boolean warning = rebuildSegments(rule);
        return toView(rule, currentSegments(rule.getId()), warning);
    }

    @Transactional
    public RuleDtos.RuleView update(Long id, RuleDtos.RuleRequest request) {
        validateRequest(request);
        RuleDoc rule = requireRule(id);
        boolean contentChanged = !rule.getContent().equals(request.content().trim());
        boolean enabling = "ENABLED".equals(request.status()) && !"ENABLED".equals(rule.getStatus());
        rule.setTitle(request.title().trim());
        rule.setContent(request.content().trim());
        rule.setStatus(request.status());
        rule.setUpdatedAt(LocalDateTime.now());
        ruleMapper.updateById(rule);
        boolean warning = false;
        if (contentChanged || enabling || currentSegments(id).isEmpty()) {
            warning = rebuildSegments(rule);
        }
        return toView(rule, currentSegments(id), warning || hasMissingVector(id));
    }

    public RuleDtos.RuleView detail(Long id) {
        RuleDoc rule = requireRule(id);
        return toView(rule, currentSegments(id), hasMissingVector(id));
    }

    public RuleDtos.SegmentSourceView segmentSource(Long segmentId) {
        RuleSegment segment = segmentMapper.selectById(segmentId);
        if (segment == null) {
            throw BusinessException.notFound("RULE_SEGMENT_NOT_FOUND", "规则片段不存在");
        }
        RuleDoc rule = requireRule(segment.getRuleId());
        return new RuleDtos.SegmentSourceView(segment.getId(), rule.getId(), rule.getTitle(),
                segment.getSegmentNo(), segment.getContent(), segment.getStatus(), rule.getStatus());
    }

    public List<RetrievableSegment> retrievableSegments() {
        List<RuleDoc> rules = ruleMapper.selectList(new LambdaQueryWrapper<RuleDoc>()
                .eq(RuleDoc::getStatus, "ENABLED"));
        if (rules.isEmpty()) {
            return List.of();
        }
        Map<Long, RuleDoc> ruleMap = rules.stream().collect(Collectors.toMap(RuleDoc::getId, Function.identity()));
        List<RuleSegment> segments = segmentMapper.selectList(new LambdaQueryWrapper<RuleSegment>()
                .in(RuleSegment::getRuleId, ruleMap.keySet())
                .eq(RuleSegment::getStatus, "ENABLED")
                .isNotNull(RuleSegment::getEmbeddingJson)
                .ne(RuleSegment::getEmbeddingJson, ""));
        return segments.stream()
                .map(segment -> new RetrievableSegment(segment, ruleMap.get(segment.getRuleId())))
                .toList();
    }

    @Transactional
    public void ensureInitialRules(Long adminId) {
        createSeedIfMissing(adminId, "未发货仅退款规则",
                "订单尚未发货且已经支付时，可以申请仅退款。\n\n仅退款金额不得超过订单实付金额。客服应当在提交前核对订单支付状态。",
                "订单未发货且已支付时，可以办理仅退款。退款金额不能超过订单实付金额。");
        createSeedIfMissing(adminId, "已发货退货退款规则",
                "订单已经发货或已经完成时，可以申请退货退款。\n\n退货退款金额不得超过订单实付金额扣除其他已提交售后后的剩余金额。",
                "订单已发货或已完成时，可以办理退货退款。退款金额不能超过剩余可退金额。");
    }

    private void createSeedIfMissing(Long adminId, String title, String content, String alternateContent) {
        RuleDoc existing = ruleMapper.selectOne(new LambdaQueryWrapper<RuleDoc>().eq(RuleDoc::getTitle, title));
        if (existing == null) {
            RuleDoc rule = new RuleDoc();
            rule.setTitle(title);
            rule.setContent(content);
            rule.setStatus("ENABLED");
            rule.setCreatedBy(adminId);
            rule.setCreatedAt(LocalDateTime.now());
            rule.setUpdatedAt(LocalDateTime.now());
            ruleMapper.insert(rule);
            rebuildSegments(rule);
        } else if ("ENABLED".equals(existing.getStatus()) && hasMissingVector(existing.getId())) {
            rebuildSegments(existing);
        }
    }

    private boolean rebuildSegments(RuleDoc rule) {
        segmentMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<RuleSegment>()
                .eq(RuleSegment::getRuleId, rule.getId())
                .set(RuleSegment::getStatus, "DISABLED"));
        boolean warning = false;
        List<String> parts = splitSegments(rule.getContent());
        List<List<Double>> embeddings = new ArrayList<>();
        for (int i = 0; i < parts.size(); i++) {
            embeddings.add(null);
        }
        if ("ENABLED".equals(rule.getStatus()) && !parts.isEmpty()) {
            try {
                List<List<Double>> batch = openAiClient.embedBatch(parts);
                for (int i = 0; i < batch.size(); i++) {
                    embeddings.set(i, batch.get(i));
                }
            } catch (OpenAiException batchFailure) {
                for (int i = 0; i < parts.size(); i++) {
                    try {
                        embeddings.set(i, openAiClient.embed(parts.get(i)));
                    } catch (OpenAiException ex) {
                        warning = true;
                    }
                }
            }
        }
        int no = 1;
        for (int i = 0; i < parts.size(); i++) {
            String part = parts.get(i);
            RuleSegment segment = new RuleSegment();
            segment.setRuleId(rule.getId());
            segment.setSegmentNo(no++);
            segment.setContent(part);
            segment.setStatus("ENABLED".equals(rule.getStatus()) ? "ENABLED" : "DISABLED");
            segment.setCreatedAt(LocalDateTime.now());
            if ("ENABLED".equals(rule.getStatus()) && embeddings.get(i) != null) {
                try {
                    segment.setEmbeddingJson(objectMapper.writeValueAsString(embeddings.get(i)));
                } catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
                    warning = true;
                }
            }
            segmentMapper.insert(segment);
        }
        return warning;
    }

    public List<String> splitSegments(String content) {
        String normalized = content.replace("\r\n", "\n").replace('\r', '\n');
        String[] paragraphs = normalized.split("\\n\\s*\\n");
        List<String> result = new ArrayList<>();
        for (String raw : paragraphs) {
            String paragraph = raw.trim();
            if (paragraph.isEmpty()) {
                continue;
            }
            if (paragraph.length() <= 400) {
                result.add(paragraph);
                continue;
            }
            int start = 0;
            while (start < paragraph.length()) {
                int end = Math.min(start + 400, paragraph.length());
                result.add(paragraph.substring(start, end));
                if (end == paragraph.length()) {
                    break;
                }
                start += 350;
            }
        }
        return result;
    }

    private List<RuleSegment> currentSegments(Long ruleId) {
        return segmentMapper.selectList(new LambdaQueryWrapper<RuleSegment>()
                .eq(RuleSegment::getRuleId, ruleId)
                .eq(RuleSegment::getStatus, "ENABLED")
                .orderByAsc(RuleSegment::getSegmentNo));
    }

    private boolean hasMissingVector(Long ruleId) {
        return segmentMapper.selectCount(new LambdaQueryWrapper<RuleSegment>()
                .eq(RuleSegment::getRuleId, ruleId)
                .eq(RuleSegment::getStatus, "ENABLED")
                .and(wrapper -> wrapper.isNull(RuleSegment::getEmbeddingJson).or().eq(RuleSegment::getEmbeddingJson, ""))) > 0;
    }

    private RuleDoc requireRule(Long id) {
        RuleDoc rule = ruleMapper.selectById(id);
        if (rule == null) {
            throw BusinessException.notFound("RULE_NOT_FOUND", "规则不存在");
        }
        return rule;
    }

    private RuleDtos.RuleView toView(RuleDoc rule, List<RuleSegment> segments, boolean vectorWarning) {
        return new RuleDtos.RuleView(rule.getId(), rule.getTitle(), rule.getContent(), rule.getStatus(),
                segments.stream().map(RuleDtos.SegmentView::from).toList(), vectorWarning,
                rule.getCreatedAt(), rule.getUpdatedAt());
    }

    private void validateRequest(RuleDtos.RuleRequest request) {
        if (request == null || !StringUtils.hasText(request.title())) {
            throw BusinessException.badRequest("RULE_TITLE_REQUIRED", "请输入规则标题");
        }
        if (!StringUtils.hasText(request.content())) {
            throw BusinessException.badRequest("RULE_CONTENT_REQUIRED", "请输入规则正文");
        }
        validateStatus(request.status());
    }

    private void validateStatus(String status) {
        if (!RULE_STATUSES.contains(status)) {
            throw BusinessException.badRequest("RULE_STATUS_INVALID", "规则状态不正确");
        }
    }

    public record RetrievableSegment(RuleSegment segment, RuleDoc rule) {
    }
}
