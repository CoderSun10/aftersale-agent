package com.example.aftersale.order;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class OrderDtos {
    private OrderDtos() {
    }

    public record OrderItemRequest(String productName, Integer quantity, BigDecimal unitPrice) {
    }

    public record OrderRequest(String orderNo, String buyerName, String buyerPhone, String payStatus,
                               String orderStatus, BigDecimal paidAmount, String logisticsNo,
                               String logisticsStatus, String remark, List<OrderItemRequest> items) {
    }

    public record OrderItemView(Long id, Integer lineNo, String productName, Integer quantity,
                                BigDecimal unitPrice, BigDecimal amount) {
        public static OrderItemView from(OrderItem item) {
            return new OrderItemView(item.getId(), item.getLineNo(), item.getProductName(),
                    item.getQuantity(), item.getUnitPrice(), item.getAmount());
        }
    }

    public record OrderView(Long id, String orderNo, String buyerName, String buyerPhone,
                            String payStatus, String orderStatus, BigDecimal paidAmount,
                            String logisticsNo, String logisticsStatus, String remark,
                            List<OrderItemView> items, LocalDateTime createdAt, LocalDateTime updatedAt) {
    }
}
