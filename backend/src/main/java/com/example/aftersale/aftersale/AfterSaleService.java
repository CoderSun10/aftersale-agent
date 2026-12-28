package com.example.aftersale.aftersale;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.aftersale.auth.AuthContext;
import com.example.aftersale.common.BusinessException;
import com.example.aftersale.common.PageResult;
import com.example.aftersale.order.OrderMain;
import com.example.aftersale.order.OrderMainMapper;
import com.example.aftersale.order.OrderService;
import com.example.aftersale.rule.RuleDoc;
import com.example.aftersale.rule.RuleDocMapper;
import com.example.aftersale.rule.RuleSegment;
import com.example.aftersale.rule.RuleSegmentMapper;
import com.example.aftersale.user.SysUser;
import com.example.aftersale.user.SysUserMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class AfterSaleService {
    private static final Set<String> TYPES = Set.of("REFUND_ONLY", "RETURN_REFUND", "EXCHANGE");
    private static final Set<String> STATUSES = Set.of("DRAFT", "SUBMITTED", "CLOSED");

    private final AfterSaleMapper afterSaleMapper;
    private final AfterSaleCitationMapper citationMapper;
    private final OrderService orderService;
    private final OrderMainMapper orderMapper;
    private final RuleSegmentMapper segmentMapper;
    private final RuleDocMapper ruleMapper;
    private final SysUserMapper userMapper;

    public AfterSaleService(AfterSaleMapper afterSaleMapper, AfterSaleCitationMapper citationMapper,
                            OrderService orderService, OrderMainMapper orderMapper,
                            RuleSegmentMapper segmentMapper, RuleDocMapper ruleMapper, SysUserMapper userMapper) {
        this.afterSaleMapper = afterSaleMapper;
        this.citationMapper = citationMapper;
        this.orderService = orderService;
        this.orderMapper = orderMapper;
        this.segmentMapper = segmentMapper;
        this.ruleMapper = ruleMapper;
        this.userMapper = userMapper;
    }

    public PageResult<AfterSaleDtos.AfterSaleView> list(int page, int size, String orderNo, String type, String status) {
        LambdaQueryWrapper<AfterSale> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(orderNo)) {
            wrapper.like(AfterSale::getOrderNo, orderNo.trim());
        }
        if (StringUtils.hasText(type)) {
            wrapper.eq(AfterSale::getType, normalizeType(type));
        }
        if (StringUtils.hasText(status)) {
            validateStatus(status);
            wrapper.eq(AfterSale::getStatus, status);
        }
        wrapper.orderByDesc(AfterSale::getId);
        Page<AfterSale> result = afterSaleMapper.selectPage(new Page<>(page, size), wrapper);
        List<AfterSaleDtos.AfterSaleView> records = result.getRecords().stream()
                .map(item -> toView(item, List.of()))
                .toList();
        return new PageResult<>(records, result.getTotal(), page, size);
    }

    public AfterSaleDtos.AfterSaleView detail(Long id) {
        AfterSale afterSale = requireAfterSale(id);
        return toView(afterSale, citationsOf(id));
    }

    @Transactional
    public AfterSaleDtos.AfterSaleView createManualDraft(AfterSaleDtos.DraftRequest request) {
        String key = "manual-" + UUID.randomUUID();
        AfterSale created = createDraft(key, request.orderNo(), request.type(), request.refundAmount(), request.replyText(), List.of(), true);
        return detail(created.getId());
    }

    @Transactional
    public AfterSale saveToolDraft(String idempotencyKey, String orderNo, String type, BigDecimal refundAmount,
                                   String replyText, List<Long> citationSegmentIds) {
        if (!StringUtils.hasText(idempotencyKey)) {
            throw BusinessException.badRequest("TOOL_ARGUMENT_INVALID", "工具参数不正确");
        }
        AfterSale existing = afterSaleMapper.selectOne(new LambdaQueryWrapper<AfterSale>()
                .eq(AfterSale::getIdempotencyKey, idempotencyKey.trim()));
        if (existing != null) {
            return existing;
        }
        try {
            return createDraft(idempotencyKey.trim(), orderNo, type, refundAmount, replyText,
                    citationSegmentIds == null ? List.of() : citationSegmentIds, false);
        } catch (DuplicateKeyException ex) {
            AfterSale duplicated = afterSaleMapper.selectOne(new LambdaQueryWrapper<AfterSale>()
                    .eq(AfterSale::getIdempotencyKey, idempotencyKey.trim()));
            if (duplicated != null) {
                return duplicated;
            }
            throw ex;
        }
    }

    private AfterSale createDraft(String idempotencyKey, String orderNo, String typeValue, BigDecimal amountValue,
                                  String replyText, List<Long> citationSegmentIds, boolean manual) {
        if (!StringUtils.hasText(orderNo)) {
            throw BusinessException.notFound("ORDER_NOT_FOUND", "订单不存在");
        }
        OrderMain order = orderService.requireByOrderNo(orderNo.trim());
        order = orderMapper.selectByIdForUpdate(order.getId());
        if (order == null) {
            throw BusinessException.notFound("ORDER_NOT_FOUND", "订单不存在");
        }
        if ("CLOSED".equals(order.getOrderStatus())) {
            throw BusinessException.badRequest("ORDER_CLOSED_AFTERSALE", "已关闭订单不能新建售后");
        }
        String type = normalizeType(typeValue);
        BigDecimal amount = normalizeAmount(amountValue);
        validateDraftValues(type, amount, replyText);
        AfterSale draftOnOrder = afterSaleMapper.selectOne(new LambdaQueryWrapper<AfterSale>()
                .eq(AfterSale::getOrderId, order.getId())
                .eq(AfterSale::getStatus, "DRAFT"));
        if (draftOnOrder != null) {
            throw BusinessException.conflict("DRAFT_CONFLICT", "该订单已有一张草稿");
        }
        AfterSale afterSale = new AfterSale();
        afterSale.setAfterSaleNo(generateAfterSaleNo());
        afterSale.setOrderId(order.getId());
        afterSale.setOrderNo(order.getOrderNo());
        afterSale.setType(type);
        afterSale.setRefundAmount(amount);
        afterSale.setReplyText(replyText.trim());
        afterSale.setStatus("DRAFT");
        afterSale.setIdempotencyKey(idempotencyKey);
        afterSale.setCreatedBy(AuthContext.get().id());
        afterSale.setCreatedAt(LocalDateTime.now());
        afterSale.setUpdatedAt(LocalDateTime.now());
        afterSaleMapper.insert(afterSale);
        for (Long segmentId : citationSegmentIds) {
            AfterSaleCitation citation = new AfterSaleCitation();
            citation.setAfterSaleId(afterSale.getId());
            citation.setSegmentId(segmentId);
            citation.setCreatedAt(LocalDateTime.now());
            citationMapper.insert(citation);
        }
        return afterSale;
    }

    @Transactional
    public AfterSaleDtos.AfterSaleView updateDraft(Long id, AfterSaleDtos.DraftUpdateRequest request) {
        AfterSale afterSale = afterSaleMapper.selectByIdForUpdate(id);
        if (afterSale == null) {
            throw BusinessException.notFound("AFTERSALE_NOT_FOUND", "售后单不存在");
        }
        requireOwnerOrAdmin(afterSale, "没有权限修改这张草稿");
        if (!"DRAFT".equals(afterSale.getStatus())) {
            throw BusinessException.badRequest("AFTERSALE_NOT_DRAFT", "只有草稿可以修改或提交");
        }
        String type = normalizeType(request.type());
        BigDecimal amount = normalizeAmount(request.refundAmount());
        validateDraftValues(type, amount, request.replyText());
        afterSale.setType(type);
        afterSale.setRefundAmount(amount);
        afterSale.setReplyText(request.replyText().trim());
        afterSale.setUpdatedAt(LocalDateTime.now());
        afterSaleMapper.updateById(afterSale);
        return detail(id);
    }

    @Transactional
    public AfterSaleDtos.AfterSaleView submit(Long id) {
        AfterSale afterSale = afterSaleMapper.selectByIdForUpdate(id);
        if (afterSale == null) {
            throw BusinessException.notFound("AFTERSALE_NOT_FOUND", "售后单不存在");
        }
        requireOwnerOrAdmin(afterSale, "没有权限执行此操作");
        if (!"DRAFT".equals(afterSale.getStatus())) {
            if ("CLOSED".equals(afterSale.getStatus())) {
                throw BusinessException.badRequest("AFTERSALE_CLOSED", "已关闭的售后单不能再操作");
            }
            throw BusinessException.badRequest("AFTERSALE_NOT_DRAFT", "只有草稿可以修改或提交");
        }
        OrderMain order = orderMapper.selectByIdForUpdate(afterSale.getOrderId());
        if (order == null) {
            throw BusinessException.notFound("ORDER_NOT_FOUND", "订单不存在");
        }
        if ("CLOSED".equals(order.getOrderStatus())) {
            throw BusinessException.badRequest("AFTERSALE_ORDER_CLOSED", "已关闭订单不能提交售后");
        }
        if (!"PAID".equals(order.getPayStatus())) {
            throw BusinessException.badRequest("AFTERSALE_ORDER_UNPAID", "未支付订单不能提交售后");
        }
        if (("RETURN_REFUND".equals(afterSale.getType()) || "EXCHANGE".equals(afterSale.getType()))
                && !("SHIPPED".equals(order.getOrderStatus()) || "COMPLETED".equals(order.getOrderStatus()))) {
            throw BusinessException.badRequest("AFTERSALE_ORDER_PENDING", "待发货订单不能提交退货退款或换货");
        }
        BigDecimal amount = afterSale.getRefundAmount().setScale(2, RoundingMode.HALF_UP);
        if (amount.compareTo(BigDecimal.ZERO) < 0) {
            throw BusinessException.badRequest("REFUND_AMOUNT_INVALID", "退款金额不能小于 0");
        }
        if ("EXCHANGE".equals(afterSale.getType()) && amount.compareTo(BigDecimal.ZERO) != 0) {
            throw BusinessException.badRequest("EXCHANGE_AMOUNT_INVALID", "换货退款金额必须为 0");
        }
        if ("REFUND_ONLY".equals(afterSale.getType()) || "RETURN_REFUND".equals(afterSale.getType())) {
            BigDecimal occupied = afterSaleMapper.sumSubmittedAmountExcluding(order.getId(), afterSale.getId())
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal remaining = order.getPaidAmount().subtract(occupied).setScale(2, RoundingMode.HALF_UP);
            if (amount.compareTo(remaining) > 0) {
                throw BusinessException.badRequest("AFTERSALE_AMOUNT_EXCEEDED", "退款金额超过剩余可退金额");
            }
        }
        int updated = afterSaleMapper.update(null, new LambdaUpdateWrapper<AfterSale>()
                .eq(AfterSale::getId, afterSale.getId())
                .eq(AfterSale::getStatus, "DRAFT")
                .set(AfterSale::getStatus, "SUBMITTED")
                .set(AfterSale::getSubmittedBy, AuthContext.get().id())
                .set(AfterSale::getSubmittedAt, LocalDateTime.now())
                .set(AfterSale::getUpdatedAt, LocalDateTime.now()));
        if (updated == 0) {
            throw BusinessException.conflict("AFTERSALE_SUBMIT_CONFLICT", "该售后单已提交，请刷新查看");
        }
        return detail(id);
    }

    @Transactional
    public AfterSaleDtos.AfterSaleView close(Long id) {
        AfterSale afterSale = afterSaleMapper.selectByIdForUpdate(id);
        if (afterSale == null) {
            throw BusinessException.notFound("AFTERSALE_NOT_FOUND", "售后单不存在");
        }
        if ("CLOSED".equals(afterSale.getStatus())) {
            throw BusinessException.badRequest("AFTERSALE_CLOSED", "已关闭的售后单不能再操作");
        }
        if ("DRAFT".equals(afterSale.getStatus())) {
            requireOwnerOrAdmin(afterSale, "没有权限关闭这张草稿");
        } else if (!AuthContext.get().isAdmin()) {
            throw BusinessException.forbidden("没有权限执行此操作");
        }
        afterSale.setStatus("CLOSED");
        afterSale.setClosedBy(AuthContext.get().id());
        afterSale.setClosedAt(LocalDateTime.now());
        afterSale.setUpdatedAt(LocalDateTime.now());
        afterSaleMapper.updateById(afterSale);
        return detail(id);
    }

    public List<AfterSale> openAfterSalesByOrder(Long orderId) {
        return afterSaleMapper.selectList(new LambdaQueryWrapper<AfterSale>()
                .eq(AfterSale::getOrderId, orderId)
                .ne(AfterSale::getStatus, "CLOSED")
                .orderByDesc(AfterSale::getId));
    }

    public AfterSale requireAfterSale(Long id) {
        AfterSale afterSale = afterSaleMapper.selectById(id);
        if (afterSale == null) {
            throw BusinessException.notFound("AFTERSALE_NOT_FOUND", "售后单不存在");
        }
        return afterSale;
    }

    public String normalizeType(String type) {
        if ("仅退款".equals(type)) {
            return "REFUND_ONLY";
        }
        if ("退货退款".equals(type)) {
            return "RETURN_REFUND";
        }
        if ("换货".equals(type)) {
            return "EXCHANGE";
        }
        if (!TYPES.contains(type)) {
            throw BusinessException.badRequest("AFTERSALE_TYPE_INVALID", "售后类型不正确");
        }
        return type;
    }

    private void validateStatus(String status) {
        if (!STATUSES.contains(status)) {
            throw BusinessException.badRequest("AFTERSALE_STATUS_INVALID", "售后状态不正确");
        }
    }

    private BigDecimal normalizeAmount(BigDecimal amount) {
        BigDecimal value = amount == null ? BigDecimal.ZERO : amount;
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private void validateDraftValues(String type, BigDecimal amount, String replyText) {
        if (amount.compareTo(BigDecimal.ZERO) < 0) {
            throw BusinessException.badRequest("REFUND_AMOUNT_INVALID", "退款金额不能小于 0");
        }
        if ("EXCHANGE".equals(type) && amount.compareTo(BigDecimal.ZERO) != 0) {
            throw BusinessException.badRequest("EXCHANGE_AMOUNT_INVALID", "换货退款金额必须为 0");
        }
        if (!StringUtils.hasText(replyText)) {
            throw BusinessException.badRequest("AFTERSALE_REPLY_REQUIRED", "请输入回复正文");
        }
    }

    private void requireOwnerOrAdmin(AfterSale afterSale, String message) {
        if (!AuthContext.get().isAdmin() && !AuthContext.get().id().equals(afterSale.getCreatedBy())) {
            throw new BusinessException("FORBIDDEN", message, org.springframework.http.HttpStatus.FORBIDDEN);
        }
    }

    private List<AfterSaleDtos.CitationView> citationsOf(Long afterSaleId) {
        List<AfterSaleCitation> citations = citationMapper.selectList(new LambdaQueryWrapper<AfterSaleCitation>()
                .eq(AfterSaleCitation::getAfterSaleId, afterSaleId)
                .orderByAsc(AfterSaleCitation::getId));
        if (citations.isEmpty()) {
            return List.of();
        }
        List<Long> segmentIds = citations.stream().map(AfterSaleCitation::getSegmentId).toList();
        Map<Long, RuleSegment> segments = segmentMapper.selectBatchIds(segmentIds).stream()
                .collect(Collectors.toMap(RuleSegment::getId, Function.identity()));
        List<Long> ruleIds = segments.values().stream().map(RuleSegment::getRuleId).distinct().toList();
        Map<Long, RuleDoc> rules = ruleMapper.selectBatchIds(ruleIds).stream()
                .collect(Collectors.toMap(RuleDoc::getId, Function.identity()));
        return citations.stream().map(citation -> {
            RuleSegment segment = segments.get(citation.getSegmentId());
            RuleDoc rule = segment == null ? null : rules.get(segment.getRuleId());
            return new AfterSaleDtos.CitationView(citation.getSegmentId(),
                    rule == null ? "规则已不可用" : rule.getTitle(),
                    segment == null ? 0 : segment.getSegmentNo(),
                    segment == null ? "" : segment.getContent());
        }).toList();
    }

    private AfterSaleDtos.AfterSaleView toView(AfterSale item, List<AfterSaleDtos.CitationView> citations) {
        String createdByName = null;
        if (item.getCreatedBy() != null) {
            SysUser creator = userMapper.selectById(item.getCreatedBy());
            createdByName = creator == null ? null : creator.getUsername();
        }
        return new AfterSaleDtos.AfterSaleView(item.getId(), item.getAfterSaleNo(), item.getOrderId(), item.getOrderNo(),
                item.getType(), item.getRefundAmount(), item.getReplyText(), item.getStatus(), item.getIdempotencyKey(),
                item.getCreatedBy(), createdByName, item.getSubmittedBy(), item.getSubmittedAt(), item.getClosedBy(), item.getClosedAt(),
                citations, item.getCreatedAt(), item.getUpdatedAt());
    }

    private String generateAfterSaleNo() {
        return "AS" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
    }
}
