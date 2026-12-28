package com.example.aftersale.aftersale;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class AfterSaleDtos {
    private AfterSaleDtos() {
    }

    public record DraftRequest(String orderNo, String type, BigDecimal refundAmount, String replyText) {
    }

    public record DraftUpdateRequest(String type, BigDecimal refundAmount, String replyText) {
    }

    public record CitationView(Long segmentId, String ruleTitle, Integer segmentNo, String content) {
    }

    public record AfterSaleView(Long id, String afterSaleNo, Long orderId, String orderNo, String type,
                                BigDecimal refundAmount, String replyText, String status,
                                String idempotencyKey, Long createdBy, String createdByName, Long submittedBy,
                                LocalDateTime submittedAt, Long closedBy, LocalDateTime closedAt,
                                List<CitationView> citations, LocalDateTime createdAt, LocalDateTime updatedAt) {
    }
}
