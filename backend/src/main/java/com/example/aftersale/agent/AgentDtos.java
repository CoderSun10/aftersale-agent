package com.example.aftersale.agent;

import com.example.aftersale.aftersale.AfterSaleDtos;
import com.fasterxml.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class AgentDtos {
    private AgentDtos() {
    }

    public record CreateSessionRequest(Long orderId) {
    }

    public record AskRequest(String question, String idempotencyKey) {
    }

    public record MessageView(Long id, Integer seq, String role, String content, LocalDateTime createdAt) {
        public static MessageView from(AgentMessage message) {
            return new MessageView(message.getId(), message.getSeq(), message.getRole(), message.getContent(), message.getCreatedAt());
        }
    }

    public record ToolCallView(Long id, Long roundId, Integer seq, Integer roundSeq, String toolName,
                               String inputJson, String outputJson, LocalDateTime createdAt) {
        public static ToolCallView from(AgentToolCall call) {
            return new ToolCallView(call.getId(), call.getRoundId(), call.getSeq(), call.getRoundSeq(),
                    call.getToolName(), call.getInputJson(), call.getOutputJson(), call.getCreatedAt());
        }
    }

    public record SessionView(Long id, Long orderId, String orderNo, String summaryOrderNo,
                              String summaryAfterSaleTypes, String summaryOpenQuestions,
                              List<MessageView> messages, List<ToolCallView> toolCalls,
                              LocalDateTime createdAt, LocalDateTime updatedAt) {
    }

    public record CitationInfo(Long segmentId, String ruleTitle, Integer segmentNo, String content, BigDecimal score) {
    }

    public record AskResponse(Long roundId, String status, String answer, String errorMessage,
                              List<CitationInfo> citations, List<ToolCallView> toolCalls,
                              AfterSaleDtos.AfterSaleView draft, JsonNode orderFacts,
                              boolean ruleNotFound) {
    }
}
