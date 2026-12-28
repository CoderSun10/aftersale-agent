package com.example.aftersale.rule;

import java.time.LocalDateTime;
import java.util.List;

public final class RuleDtos {
    private RuleDtos() {
    }

    public record RuleRequest(String title, String content, String status) {
    }

    public record SegmentView(Long id, Integer segmentNo, String content, Boolean hasVector, String status) {
        public static SegmentView from(RuleSegment segment) {
            return new SegmentView(segment.getId(), segment.getSegmentNo(), segment.getContent(),
                    segment.getEmbeddingJson() != null && !segment.getEmbeddingJson().isBlank(), segment.getStatus());
        }
    }

    public record RuleView(Long id, String title, String content, String status,
                           List<SegmentView> segments, boolean vectorWarning,
                           LocalDateTime createdAt, LocalDateTime updatedAt) {
    }

    public record SegmentSourceView(Long segmentId, Long ruleId, String ruleTitle, Integer segmentNo,
                                    String content, String segmentStatus, String ruleStatus) {
    }
}
