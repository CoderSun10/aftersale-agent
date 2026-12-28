package com.example.aftersale.agent;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.aftersale.aftersale.AfterSale;
import com.example.aftersale.aftersale.AfterSaleService;
import com.example.aftersale.auth.AuthContext;
import com.example.aftersale.common.BusinessException;
import com.example.aftersale.order.OrderItem;
import com.example.aftersale.order.OrderMain;
import com.example.aftersale.order.OrderService;
import com.example.aftersale.rule.RuleDoc;
import com.example.aftersale.rule.RuleSegment;
import com.example.aftersale.rule.RuleService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class AgentService {
    private static final double SCORE_THRESHOLD = 0.55;
    private static final int MAX_TOOL_STEPS = 4;
    private static final int MAX_CONTEXT_CHARS = 6000;

    private final AgentSessionMapper sessionMapper;
    private final AgentMessageMapper messageMapper;
    private final AgentRoundMapper roundMapper;
    private final AgentToolCallMapper toolCallMapper;
    private final OrderService orderService;
    private final AfterSaleService afterSaleService;
    private final RuleService ruleService;
    private final OpenAiClient openAiClient;
    private final ObjectMapper objectMapper;
    private final java.util.concurrent.ConcurrentHashMap<Long, Object> sessionLocks = new java.util.concurrent.ConcurrentHashMap<>();

    public AgentService(AgentSessionMapper sessionMapper, AgentMessageMapper messageMapper,
                        AgentRoundMapper roundMapper, AgentToolCallMapper toolCallMapper,
                        OrderService orderService, AfterSaleService afterSaleService,
                        RuleService ruleService, OpenAiClient openAiClient, ObjectMapper objectMapper) {
        this.sessionMapper = sessionMapper;
        this.messageMapper = messageMapper;
        this.roundMapper = roundMapper;
        this.toolCallMapper = toolCallMapper;
        this.orderService = orderService;
        this.afterSaleService = afterSaleService;
        this.ruleService = ruleService;
        this.openAiClient = openAiClient;
        this.objectMapper = objectMapper;
    }

    public AgentDtos.SessionView createSession(AgentDtos.CreateSessionRequest request) {
        if (request == null || request.orderId() == null) {
            throw BusinessException.badRequest("VALIDATION_ERROR", "请求参数不正确");
        }
        OrderMain order = orderService.requireOrder(request.orderId());
        if ("CLOSED".equals(order.getOrderStatus())) {
            throw BusinessException.badRequest("ORDER_CLOSED_AFTERSALE", "已关闭订单不能新建售后");
        }
        AgentSession session = findSession(order.getId(), AuthContext.get().id());
        if (session == null) {
            session = new AgentSession();
            session.setOrderId(order.getId());
            session.setUserId(AuthContext.get().id());
            session.setCreatedAt(LocalDateTime.now());
            session.setUpdatedAt(LocalDateTime.now());
            try {
                sessionMapper.insert(session);
            } catch (DuplicateKeyException ex) {
                session = findSession(order.getId(), AuthContext.get().id());
            }
        }
        return detail(session.getId());
    }

    public AgentDtos.SessionView getOrCreateByOrder(Long orderId) {
        return createSession(new AgentDtos.CreateSessionRequest(orderId));
    }

    public AgentDtos.SessionView detail(Long sessionId) {
        AgentSession session = requireAccessibleSession(sessionId);
        OrderMain order = orderService.requireOrder(session.getOrderId());
        List<AgentDtos.MessageView> messages = messagesOf(session.getId()).stream()
                .map(AgentDtos.MessageView::from)
                .toList();
        List<AgentDtos.ToolCallView> calls = toolCallMapper.selectList(new LambdaQueryWrapper<AgentToolCall>()
                        .eq(AgentToolCall::getSessionId, session.getId())
                        .orderByAsc(AgentToolCall::getSeq))
                .stream().map(AgentDtos.ToolCallView::from).toList();
        return new AgentDtos.SessionView(session.getId(), session.getOrderId(), order.getOrderNo(),
                session.getSummaryOrderNo(), session.getSummaryAfterSaleTypes(), session.getSummaryOpenQuestions(),
                messages, calls, session.getCreatedAt(), session.getUpdatedAt());
    }

    public AgentDtos.AskResponse ask(Long sessionId, AgentDtos.AskRequest request) {
        AgentSession session = requireAccessibleSession(sessionId);
        Object lock = sessionLocks.computeIfAbsent(session.getId(), key -> new Object());
        synchronized (lock) {
            return askInternal(session, request);
        }
    }

    private AgentDtos.AskResponse askInternal(AgentSession session, AgentDtos.AskRequest request) {
        if (request == null || !StringUtils.hasText(request.question())) {
            throw BusinessException.badRequest("QUESTION_REQUIRED", "请输入要咨询的问题");
        }
        String question = request.question().trim();
        AgentMessage userMessage = insertMessage(session.getId(), "USER", question);
        AgentRound round = new AgentRound();
        round.setSessionId(session.getId());
        round.setUserMessageId(userMessage.getId());
        round.setStatus("FAILED");
        round.setCreatedAt(LocalDateTime.now());
        roundMapper.insert(round);

        RetrievalResult retrieval;
        try {
            retrieval = retrieve(question);
        } catch (OpenAiException ex) {
            return finishFailure(round, "规则检索暂时不可用，请稍后再试", List.of(), null, null, List.of());
        }

        List<Long> retrievedIds = retrieval.items().stream().map(item -> item.segment().getId()).toList();
        try {
            round.setRetrievedSegmentIds(objectMapper.writeValueAsString(retrievedIds));
        } catch (Exception ex) {
            round.setRetrievedSegmentIds("[]");
        }
        round.setMaxScore(BigDecimal.valueOf(retrieval.maxScore()).setScale(6, RoundingMode.HALF_UP));
        roundMapper.updateById(round);

        if (retrieval.items().isEmpty() || retrieval.maxScore() < SCORE_THRESHOLD) {
            round.setRetrievedSegmentIds("[]");
            round.setStatus("NO_RULE");
            roundMapper.updateById(round);
            return responseFromRound(round, List.of(), null, null, List.of());
        }

        try {
            compressIfNeeded(session, userMessage);
        } catch (OpenAiException ex) {
            return finishFailure(round, "会话摘要生成失败，请稍后再试", List.of(), null, null, List.of());
        } catch (BusinessException ex) {
            return finishFailure(round, ex.getMessage(), List.of(), null, null, List.of());
        }

        List<AgentDtos.ToolCallView> roundCalls = new ArrayList<>();
        ObjectNode latestOrderFacts = null;
        Long draftId = null;
        int roundSeq = 0;

        ArrayNode messages;
        try {
            messages = buildContextMessages(session, userMessage, question, retrieval, request.idempotencyKey());
        } catch (BusinessException ex) {
            return finishFailure(round, ex.getMessage(), roundCalls, null, null, retrievedIds);
        }

        for (int iteration = 0; iteration < 10; iteration++) {
            ObjectNode chatBody = objectMapper.createObjectNode();
            chatBody.set("messages", messages);
            chatBody.set("tools", toolSchemas());
            chatBody.put("tool_choice", "auto");
            chatBody.put("temperature", 0.1);
            JsonNode response;
            try {
                response = openAiClient.chatCompletion(chatBody);
            } catch (OpenAiException ex) {
                String message = ex.isTimeout() ? "本次生成超时，请重新提问" : "外部服务暂时不可用，请稍后再试";
                return finishFailure(round, message, roundCalls, draftId, latestOrderFacts, retrievedIds);
            }
            JsonNode modelMessage = response.path("choices").path(0).path("message");
            if (modelMessage == null || modelMessage.isMissingNode()) {
                return finishFailure(round, "外部服务暂时不可用，请稍后再试", roundCalls, draftId, latestOrderFacts, retrievedIds);
            }
            JsonNode toolCalls = modelMessage.path("tool_calls");
            if (toolCalls.isArray() && !toolCalls.isEmpty()) {
                ObjectNode assistantToolMessage = objectMapper.createObjectNode();
                assistantToolMessage.put("role", "assistant");
                if (!modelMessage.path("content").isMissingNode() && !modelMessage.path("content").isNull()) {
                    assistantToolMessage.put("content", modelMessage.path("content").asText());
                } else {
                    assistantToolMessage.putNull("content");
                }
                assistantToolMessage.set("tool_calls", toolCalls);
                messages.add(assistantToolMessage);

                for (JsonNode toolCall : toolCalls) {
                    roundSeq++;
                    String toolName = toolCall.path("function").path("name").asText("");
                    String arguments = toolCall.path("function").path("arguments").asText("{}");
                    ToolExecution execution;
                    if (roundSeq > MAX_TOOL_STEPS) {
                        ObjectNode output = objectMapper.createObjectNode();
                        output.put("error", "TOOL_STEP_EXHAUSTED");
                        output.put("message", "本轮工具步数已用完");
                        execution = new ToolExecution(output, null, null);
                    } else {
                        execution = executeTool(toolName, arguments, retrieval, request.idempotencyKey());
                    }
                    AgentDtos.ToolCallView callView = recordToolCall(session.getId(), round.getId(), roundSeq,
                            toolName, arguments, execution.output());
                    roundCalls.add(callView);
                    if (execution.draftId() != null) {
                        draftId = execution.draftId();
                    }
                    if (execution.orderFacts() != null) {
                        latestOrderFacts = execution.orderFacts();
                    }
                    ObjectNode toolMessage = objectMapper.createObjectNode();
                    toolMessage.put("role", "tool");
                    toolMessage.put("tool_call_id", toolCall.path("id").asText("call_" + roundSeq));
                    try {
                        toolMessage.put("content", objectMapper.writeValueAsString(execution.output()));
                    } catch (Exception ex) {
                        toolMessage.put("content", "{\"error\":\"TOOL_ARGUMENT_INVALID\",\"message\":\"工具参数不正确\"}");
                    }
                    messages.add(toolMessage);
                    if (roundSeq > MAX_TOOL_STEPS) {
                        round.setStatus("STEP_EXHAUSTED");
                        return finishFailure(round, "本轮工具步数已用完", roundCalls, draftId, latestOrderFacts, retrievedIds);
                    }
                }
                continue;
            }

            String content = modelMessage.path("content").asText("");
            FinalAnswer finalAnswer = parseFinalAnswer(content, new HashSet<>(retrievedIds));
            if (finalAnswer == null || leaksOrderFacts(finalAnswer.answer(), latestOrderFacts)) {
                round.setStatus("NO_RULE");
                roundMapper.updateById(round);
                return responseFromRound(round, roundCalls, draftId, latestOrderFacts,
                        citationDetails(retrieval, List.of()));
            }
            insertMessage(session.getId(), "ASSISTANT", finalAnswer.answer());
            round.setAnswer(finalAnswer.answer());
            round.setStatus("ANSWERED");
            roundMapper.updateById(round);
            return responseFromRound(round, roundCalls, draftId, latestOrderFacts,
                    citationDetails(retrieval, finalAnswer.citations()));
        }
        round.setStatus("STEP_EXHAUSTED");
        return finishFailure(round, "本轮工具步数已用完", roundCalls, draftId, latestOrderFacts, retrievedIds);
    }

    private RetrievalResult retrieve(String question) {
        List<Double> questionEmbedding = openAiClient.embed(question);
        List<RetrievedItem> scored = new ArrayList<>();
        for (RuleService.RetrievableSegment item : ruleService.retrievableSegments()) {
            try {
                List<Double> embedding = objectMapper.readValue(item.segment().getEmbeddingJson(), new TypeReference<>() {
                });
                double score = cosine(questionEmbedding, embedding);
                scored.add(new RetrievedItem(item.segment(), item.rule(), score));
            } catch (Exception ignored) {
                // 损坏向量不参与检索，仍保留原文用于出处追溯。
            }
        }
        scored.sort(Comparator.comparingDouble(RetrievedItem::score).reversed());
        List<RetrievedItem> top = scored.stream().limit(5).toList();
        double max = top.isEmpty() ? 0 : top.get(0).score();
        return new RetrievalResult(top, max);
    }

    private double cosine(List<Double> left, List<Double> right) {
        if (left == null || right == null || left.isEmpty() || left.size() != right.size()) {
            return 0;
        }
        double dot = 0;
        double leftNorm = 0;
        double rightNorm = 0;
        for (int i = 0; i < left.size(); i++) {
            dot += left.get(i) * right.get(i);
            leftNorm += left.get(i) * left.get(i);
            rightNorm += right.get(i) * right.get(i);
        }
        if (leftNorm == 0 || rightNorm == 0) {
            return 0;
        }
        return dot / (Math.sqrt(leftNorm) * Math.sqrt(rightNorm));
    }

    private void compressIfNeeded(AgentSession session, AgentMessage currentMessage) {
        List<AgentMessage> before = messagesOf(session.getId()).stream()
                .filter(message -> message.getSeq() < currentMessage.getSeq())
                .toList();
        if (before.size() <= 6) {
            return;
        }
        int compressedUpToSeq = session.getCompressedUpToSeq() == null ? 0 : session.getCompressedUpToSeq();
        List<AgentMessage> uncompressed = before.stream()
                .filter(message -> message.getSeq() > compressedUpToSeq)
                .toList();
        int moveCount = uncompressed.size() - 6;
        if (moveCount <= 0) {
            return;
        }
        List<AgentMessage> older = uncompressed.subList(0, moveCount);
        StringBuilder input = new StringBuilder();
        input.append("旧摘要：\n");
        input.append("订单号：").append(nullToEmpty(session.getSummaryOrderNo())).append('\n');
        input.append("售后类型：").append(nullToEmpty(session.getSummaryAfterSaleTypes())).append('\n');
        input.append("未决问题：").append(nullToEmpty(session.getSummaryOpenQuestions())).append("\n\n");
        input.append("将移出窗口的消息：\n");
        for (AgentMessage message : older) {
            input.append(message.getRole()).append('：').append(message.getContent()).append('\n');
        }
        ObjectNode body = objectMapper.createObjectNode();
        ArrayNode messages = objectMapper.createArrayNode();
        messages.add(textMessage("system", "你是会话摘要压缩器。只输出 JSON 对象，字段为 orderNo、afterSaleTypes、openQuestions。摘要不写金额、不写物流单号。"));
        messages.add(textMessage("user", input.toString()));
        body.set("messages", messages);
        body.put("temperature", 0);
        JsonNode response = openAiClient.chatCompletion(body);
        String content = response.path("choices").path(0).path("message").path("content").asText("");
        try {
            JsonNode json = objectMapper.readTree(content);
            String types = sanitizeAfterSaleTypes(json.path("afterSaleTypes").asText(null));
            String openQuestions = sanitizeOpenQuestions(json.path("openQuestions").asText(""));
            session.setSummaryOrderNo(orderService.requireOrder(session.getOrderId()).getOrderNo());
            session.setSummaryAfterSaleTypes(StringUtils.hasText(types) ? types : session.getSummaryAfterSaleTypes());
            session.setSummaryOpenQuestions(openQuestions);
            session.setCompressedUpToSeq(older.get(older.size() - 1).getSeq());
            session.setUpdatedAt(LocalDateTime.now());
            sessionMapper.updateById(session);
        } catch (Exception ex) {
            throw new OpenAiException("摘要返回格式不正确", false);
        }
    }

    private ArrayNode buildContextMessages(AgentSession session, AgentMessage currentMessage, String question,
                                           RetrievalResult retrieval, String idempotencyKey) {
        String summaryOrderNo = session.getSummaryOrderNo();
        String summaryTypes = session.getSummaryAfterSaleTypes();
        String summaryOpenQuestions = session.getSummaryOpenQuestions();
        ArrayNode messages = objectMapper.createArrayNode();
        messages.add(textMessage("system", systemPrompt()));
        if (StringUtils.hasText(summaryOrderNo) || StringUtils.hasText(summaryTypes) || StringUtils.hasText(summaryOpenQuestions)) {
            String summary = "结构化摘要：\n涉及的订单号：" + nullToEmpty(summaryOrderNo)
                    + "\n已经提出的售后类型：" + nullToEmpty(summaryTypes)
                    + "\n未决问题：" + nullToEmpty(summaryOpenQuestions);
            messages.add(textMessage("user", summary));
        }
        List<AgentMessage> recent = messagesOf(session.getId()).stream()
                .filter(message -> message.getSeq() < currentMessage.getSeq())
                .sorted(Comparator.comparing(AgentMessage::getSeq).reversed())
                .limit(6)
                .sorted(Comparator.comparing(AgentMessage::getSeq))
                .toList();
        for (AgentMessage message : recent) {
            messages.add(textMessage(message.getRole().toLowerCase(), message.getContent()));
        }
        StringBuilder current = new StringBuilder();
        current.append("本轮新问题：").append(question).append("\n\n");
        current.append("本次办理订单号：").append(orderService.requireOrder(session.getOrderId()).getOrderNo()).append('\n');
        current.append("本轮幂等键：").append(StringUtils.hasText(idempotencyKey) ? idempotencyKey : "未提供，禁止调用 save_draft").append("\n\n");
        current.append("本轮可用于回答的规则片段：\n");
        for (RetrievedItem item : retrieval.items()) {
            current.append('[').append(item.segment().getId()).append(']')
                    .append(item.rule().getTitle()).append(" 第").append(item.segment().getSegmentNo()).append("段：")
                    .append(item.segment().getContent()).append('\n');
        }
        messages.add(textMessage("user", current.toString()));

        int length = messagesToLength(messages);
        if (length > MAX_CONTEXT_CHARS && StringUtils.hasText(summaryOpenQuestions) && summaryOpenQuestions.length() > 200) {
            String shortened = summaryOpenQuestions.substring(0, 200);
            for (int i = 0; i < messages.size(); i++) {
                JsonNode node = messages.get(i);
                if (node.path("content").asText("").contains(nullToEmpty(summaryOpenQuestions))) {
                    ((ObjectNode) node).put("content", "结构化摘要：\n涉及的订单号：" + nullToEmpty(summaryOrderNo)
                            + "\n已经提出的售后类型：" + nullToEmpty(summaryTypes)
                            + "\n未决问题：" + shortened);
                }
            }
            length = messagesToLength(messages);
        }
        if (length > MAX_CONTEXT_CHARS) {
            throw BusinessException.badRequest("CONTEXT_TOO_LONG", "会话过长，请新开一单会话");
        }
        return messages;
    }

    private int messagesToLength(ArrayNode messages) {
        int length = 0;
        for (JsonNode message : messages) {
            length += message.path("content").asText("").length();
        }
        return length;
    }

    private ToolExecution executeTool(String toolName, String arguments, RetrievalResult retrieval, String requestIdempotencyKey) {
        ObjectNode output = objectMapper.createObjectNode();
        try {
            JsonNode args = objectMapper.readTree(StringUtils.hasText(arguments) ? arguments : "{}");
            if ("query_order".equals(toolName)) {
                requireOnlyFields(args, Set.of("orderNo"));
                String orderNo = requiredText(args, "orderNo");
                OrderMain order = orderService.requireByOrderNoForTool(orderNo);
                if (order == null) {
                    putError(output, "ORDER_NOT_FOUND", "订单不存在");
                    return new ToolExecution(output, null, null);
                }
                output.put("orderNo", order.getOrderNo());
                output.put("payStatus", order.getPayStatus());
                output.put("orderStatus", order.getOrderStatus());
                output.put("paidAmount", order.getPaidAmount());
                output.put("logisticsNo", order.getLogisticsNo());
                output.put("logisticsStatus", order.getLogisticsStatus());
                ArrayNode items = objectMapper.createArrayNode();
                for (OrderItem item : orderService.itemsOf(order.getId())) {
                    ObjectNode line = objectMapper.createObjectNode();
                    line.put("productName", item.getProductName());
                    line.put("quantity", item.getQuantity());
                    line.put("unitPrice", item.getUnitPrice());
                    line.put("amount", item.getAmount());
                    items.add(line);
                }
                output.set("items", items);
                return new ToolExecution(output, null, output.deepCopy());
            }
            if ("query_after_sale".equals(toolName)) {
                requireOnlyFields(args, Set.of("orderNo"));
                String orderNo = requiredText(args, "orderNo");
                OrderMain order = orderService.requireByOrderNoForTool(orderNo);
                if (order == null) {
                    putError(output, "ORDER_NOT_FOUND", "订单不存在");
                    return new ToolExecution(output, null, null);
                }
                ArrayNode items = objectMapper.createArrayNode();
                for (AfterSale afterSale : afterSaleService.openAfterSalesByOrder(order.getId())) {
                    ObjectNode line = objectMapper.createObjectNode();
                    line.put("afterSaleNo", afterSale.getAfterSaleNo());
                    line.put("type", afterSale.getType());
                    line.put("refundAmount", afterSale.getRefundAmount());
                    line.put("status", afterSale.getStatus());
                    line.put("replyText", afterSale.getReplyText());
                    items.add(line);
                }
                output.set("items", items);
                return new ToolExecution(output, null, null);
            }
            if ("save_draft".equals(toolName)) {
                requireOnlyFields(args, Set.of("idempotencyKey", "orderNo", "type", "refundAmount", "replyText", "citations"));
                String idempotencyKey = requiredText(args, "idempotencyKey");
                if (!StringUtils.hasText(requestIdempotencyKey) || !requestIdempotencyKey.equals(idempotencyKey)) {
                    throw BusinessException.badRequest("TOOL_ARGUMENT_INVALID", "工具参数不正确");
                }
                String orderNo = requiredText(args, "orderNo");
                String type = afterSaleService.normalizeType(requiredText(args, "type"));
                String replyText = requiredText(args, "replyText");
                BigDecimal amount = args.has("refundAmount") && args.get("refundAmount").isNumber()
                        ? args.get("refundAmount").decimalValue() : BigDecimal.ZERO;
                List<Long> citations = new ArrayList<>();
                if (args.has("citations")) {
                    if (!args.get("citations").isArray()) {
                        throw BusinessException.badRequest("TOOL_ARGUMENT_INVALID", "工具参数不正确");
                    }
                    args.get("citations").forEach(node -> citations.add(node.asLong()));
                }
                List<Long> retrievedIds = retrieval.items().stream().map(item -> item.segment().getId()).toList();
                if (!new HashSet<>(retrievedIds).containsAll(citations)) {
                    throw BusinessException.badRequest("DRAFT_CITATION_INVALID", "引用片段不属于本轮检索结果");
                }
                if ("REFUND_ONLY".equals(type) || "RETURN_REFUND".equals(type)) {
                    if (retrievedIds.isEmpty()) {
                        throw BusinessException.badRequest("DRAFT_NO_RULE", "本轮未找到规则依据，不能保存退款类草稿");
                    }
                    if (citations.isEmpty()) {
                        throw BusinessException.badRequest("DRAFT_CITATION_REQUIRED", "退款类草稿必须引用本轮规则片段");
                    }
                }
                AfterSale saved = afterSaleService.saveToolDraft(idempotencyKey, orderNo, type, amount, replyText, citations);
                output.put("id", saved.getId());
                output.put("afterSaleNo", saved.getAfterSaleNo());
                output.put("orderNo", saved.getOrderNo());
                output.put("type", saved.getType());
                output.put("refundAmount", saved.getRefundAmount());
                output.put("replyText", saved.getReplyText());
                output.put("status", saved.getStatus());
                output.put("idempotencyKey", saved.getIdempotencyKey());
                return new ToolExecution(output, saved.getId(), null);
            }
            putError(output, "TOOL_UNSUPPORTED", "不支持的工具");
            return new ToolExecution(output, null, null);
        } catch (BusinessException ex) {
            putError(output, ex.getCode(), ex.getMessage());
            return new ToolExecution(output, null, null);
        } catch (Exception ex) {
            putError(output, "TOOL_ARGUMENT_INVALID", "工具参数不正确");
            return new ToolExecution(output, null, null);
        }
    }

    private void requireOnlyFields(JsonNode args, Set<String> allowed) {
        if (!args.isObject()) {
            throw BusinessException.badRequest("TOOL_ARGUMENT_INVALID", "工具参数不正确");
        }
        Set<String> names = new HashSet<>();
        args.fieldNames().forEachRemaining(names::add);
        if (!allowed.containsAll(names)) {
            throw BusinessException.badRequest("TOOL_ARGUMENT_INVALID", "工具参数不正确");
        }
    }

    private String requiredText(JsonNode args, String field) {
        if (!args.has(field) || !StringUtils.hasText(args.get(field).asText())) {
            throw BusinessException.badRequest("TOOL_ARGUMENT_INVALID", "工具参数不正确");
        }
        return args.get(field).asText().trim();
    }

    private void putError(ObjectNode output, String code, String message) {
        output.removeAll();
        output.put("error", code);
        output.put("message", message);
    }

    private AgentDtos.ToolCallView recordToolCall(Long sessionId, Long roundId, int roundSeq,
                                                  String toolName, String arguments, ObjectNode output) {
        long count = toolCallMapper.selectCount(new LambdaQueryWrapper<AgentToolCall>()
                .eq(AgentToolCall::getSessionId, sessionId));
        AgentToolCall call = new AgentToolCall();
        call.setSessionId(sessionId);
        call.setRoundId(roundId);
        call.setSeq((int) count + 1);
        call.setRoundSeq(roundSeq);
        call.setToolName(StringUtils.hasText(toolName) ? toolName : "unknown");
        call.setInputJson(StringUtils.hasText(arguments) ? arguments : "{}");
        try {
            call.setOutputJson(objectMapper.writeValueAsString(output));
        } catch (Exception ex) {
            call.setOutputJson("{\"error\":\"TOOL_ARGUMENT_INVALID\",\"message\":\"工具参数不正确\"}");
        }
        call.setCreatedAt(LocalDateTime.now());
        toolCallMapper.insert(call);
        return AgentDtos.ToolCallView.from(call);
    }

    private boolean leaksOrderFacts(String answer, ObjectNode orderFacts) {
        if (!StringUtils.hasText(answer) || orderFacts == null) {
            return false;
        }
        String logisticsNo = orderFacts.path("logisticsNo").asText("");
        if (StringUtils.hasText(logisticsNo) && logisticsNo.trim().length() >= 3 && answer.contains(logisticsNo.trim())) {
            return true;
        }
        if (orderFacts.path("paidAmount").isNumber()) {
            BigDecimal amount = orderFacts.path("paidAmount").decimalValue();
            if (amount.compareTo(BigDecimal.ZERO) <= 0) {
                return false;
            }
            String scaled = amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
            String plain = amount.stripTrailingZeros().toPlainString();
            return answer.contains(scaled) || answer.contains(plain);
        }
        return false;
    }

    private FinalAnswer parseFinalAnswer(String content, Set<Long> allowedCitations) {
        try {
            JsonNode json = objectMapper.readTree(content);
            String answer = json.path("answer").asText("");
            JsonNode citationsNode = json.path("citations");
            if (!StringUtils.hasText(answer) || !citationsNode.isArray() || citationsNode.isEmpty()) {
                return null;
            }
            List<Long> citations = new ArrayList<>();
            citationsNode.forEach(node -> citations.add(node.asLong()));
            if (!allowedCitations.containsAll(citations)) {
                return null;
            }
            return new FinalAnswer(answer, citations);
        } catch (Exception ex) {
            return null;
        }
    }

    private List<AgentDtos.CitationInfo> citationDetails(RetrievalResult retrieval, List<Long> citationIds) {
        Map<Long, RetrievedItem> map = retrieval.items().stream()
                .collect(Collectors.toMap(item -> item.segment().getId(), Function.identity()));
        return citationIds.stream().filter(map::containsKey).map(id -> {
            RetrievedItem item = map.get(id);
            return new AgentDtos.CitationInfo(id, item.rule().getTitle(), item.segment().getSegmentNo(),
                    item.segment().getContent(), BigDecimal.valueOf(item.score()).setScale(6, RoundingMode.HALF_UP));
        }).toList();
    }

    private AgentDtos.AskResponse finishFailure(AgentRound round, String message, List<AgentDtos.ToolCallView> calls,
                                                Long draftId, ObjectNode orderFacts, List<Long> retrievedIds) {
        if (!"STEP_EXHAUSTED".equals(round.getStatus())) {
            round.setStatus("FAILED");
        }
        round.setErrorMessage(message);
        roundMapper.updateById(round);
        RetrievalResult emptyRetrieval = new RetrievalResult(List.of(), 0);
        return responseFromRound(round, calls, draftId, orderFacts, citationDetails(emptyRetrieval, List.of()));
    }

    private AgentDtos.AskResponse responseFromRound(AgentRound round, List<AgentDtos.ToolCallView> calls,
                                                    Long draftId, ObjectNode orderFacts,
                                                    List<AgentDtos.CitationInfo> citations) {
        return new AgentDtos.AskResponse(round.getId(), round.getStatus(), round.getAnswer(), round.getErrorMessage(),
                citations, calls,
                draftId == null ? null : afterSaleService.detail(draftId), orderFacts,
                "NO_RULE".equals(round.getStatus()));
    }

    private AgentMessage insertMessage(Long sessionId, String role, String content) {
        long count = messageMapper.selectCount(new LambdaQueryWrapper<AgentMessage>()
                .eq(AgentMessage::getSessionId, sessionId));
        AgentMessage message = new AgentMessage();
        message.setSessionId(sessionId);
        message.setSeq((int) count + 1);
        message.setRole(role);
        message.setContent(content);
        message.setCreatedAt(LocalDateTime.now());
        messageMapper.insert(message);
        return message;
    }

    private List<AgentMessage> messagesOf(Long sessionId) {
        return messageMapper.selectList(new LambdaQueryWrapper<AgentMessage>()
                .eq(AgentMessage::getSessionId, sessionId)
                .orderByAsc(AgentMessage::getSeq));
    }

    private AgentSession requireAccessibleSession(Long sessionId) {
        AgentSession session = sessionMapper.selectById(sessionId);
        if (session == null) {
            throw BusinessException.notFound("SESSION_NOT_FOUND", "办理会话不存在");
        }
        if (!AuthContext.get().isAdmin() && !session.getUserId().equals(AuthContext.get().id())) {
            throw BusinessException.forbidden("没有权限查看这个会话");
        }
        return session;
    }

    private AgentSession findSession(Long orderId, Long userId) {
        return sessionMapper.selectOne(new LambdaQueryWrapper<AgentSession>()
                .eq(AgentSession::getOrderId, orderId)
                .eq(AgentSession::getUserId, userId));
    }

    private ObjectNode textMessage(String role, String content) {
        ObjectNode node = objectMapper.createObjectNode();
        node.put("role", role);
        node.put("content", content);
        return node;
    }

    private String sanitizeAfterSaleTypes(String text) {
        if (!StringUtils.hasText(text)) {
            return null;
        }
        List<String> allowed = new ArrayList<>();
        for (String type : List.of("仅退款", "退货退款", "换货")) {
            if (text.contains(type) && !allowed.contains(type)) {
                allowed.add(type);
            }
        }
        return allowed.isEmpty() ? null : String.join("、", allowed);
    }

    private String sanitizeOpenQuestions(String text) {
        String sanitized = text == null ? "" : text;
        sanitized = sanitized.replaceAll("(?i)\\b[A-Z]{1,8}[0-9][A-Z0-9-]{2,}\\b", "[单号略]");
        sanitized = sanitized.replaceAll("物流单号\\s*[:：]?\\s*[^，。；\\s]+", "物流单号[略]");
        sanitized = sanitized.replaceAll("\\d+(\\.\\d{1,2})?\\s*(元|块)?", "[金额略]");
        return sanitized.length() > 1000 ? sanitized.substring(0, 1000) : sanitized;
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private ArrayNode toolSchemas() {
        try {
            String json = """
                    [
                      {"type":"function","function":{"name":"query_order","description":"按订单号查询订单支付状态、订单状态、实付金额、物流单号、物流状态和商品行","parameters":{"type":"object","properties":{"orderNo":{"type":"string"}},"required":["orderNo"],"additionalProperties":false}}},
                      {"type":"function","function":{"name":"query_after_sale","description":"按订单号查询未关闭售后单","parameters":{"type":"object","properties":{"orderNo":{"type":"string"}},"required":["orderNo"],"additionalProperties":false}}},
                      {"type":"function","function":{"name":"save_draft","description":"把售后处理意见保存为草稿，不能提交或关闭售后","parameters":{"type":"object","properties":{"idempotencyKey":{"type":"string"},"orderNo":{"type":"string"},"type":{"type":"string","enum":["REFUND_ONLY","RETURN_REFUND","EXCHANGE"]},"refundAmount":{"type":"number"},"replyText":{"type":"string"},"citations":{"type":"array","items":{"type":"integer"}}},"required":["idempotencyKey","orderNo","type","replyText"],"additionalProperties":false}}}
                    ]
                    """;
            return (ArrayNode) objectMapper.readTree(json);
        } catch (Exception ex) {
            throw new IllegalStateException("工具结构定义不正确", ex);
        }
    }

    private String systemPrompt() {
        return """
                你是网店售后办理助手。你只能做三件事：按订单号查询订单和已有售后、根据本轮给定规则片段回答、把处理意见保存为草稿。
                你不能修改订单，不能提交售后，不能关闭售后，不能登记退款生效。
                规则回答只能根据本轮用户消息中列出的片段正文，不得编造规则。最终回答必须只输出一个 JSON 对象，不要使用 Markdown，格式为：{"answer":"中文回答","citations":[片段编号]}。
                citations 只能是本轮给出的片段编号子集且不能为空。无法根据片段回答时不要最终回答。
                如果问题需要订单金额、支付状态、物流单号、物流状态或商品行，先调用 query_order；这些事实只能来自工具返回。最终规则回答不要重复具体金额、物流单号或商品行，只说明订单事实已在页面左侧更新。
                如果需要已有售后，调用 query_after_sale。
                用户明确要求生成草稿，并且本轮幂等键不是“未提供”时，先调用 query_order 核对订单，再调用 save_draft。save_draft 的 idempotencyKey 必须原样使用本轮幂等键，退款类草稿 citations 必须使用本轮检索到的片段编号。
                工具返回错误时，可以在剩余步数内修正参数再次调用；不要伪造工具返回。
                """;
    }

    private record RetrievedItem(RuleSegment segment, RuleDoc rule, double score) {
    }

    private record RetrievalResult(List<RetrievedItem> items, double maxScore) {
    }

    private record ToolExecution(ObjectNode output, Long draftId, ObjectNode orderFacts) {
    }

    private record FinalAnswer(String answer, List<Long> citations) {
    }
}
