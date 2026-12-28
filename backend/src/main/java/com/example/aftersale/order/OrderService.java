package com.example.aftersale.order;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.aftersale.aftersale.AfterSale;
import com.example.aftersale.aftersale.AfterSaleMapper;
import com.example.aftersale.auth.AuthContext;
import com.example.aftersale.common.BusinessException;
import com.example.aftersale.common.PageResult;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Service
public class OrderService {
    private static final Set<String> PAY_STATUSES = Set.of("UNPAID", "PAID");
    private static final Set<String> ORDER_STATUSES = Set.of("PENDING_SHIPMENT", "SHIPPED", "COMPLETED", "CLOSED");

    private final OrderMainMapper orderMapper;
    private final OrderItemMapper itemMapper;
    private final AfterSaleMapper afterSaleMapper;

    public OrderService(OrderMainMapper orderMapper, OrderItemMapper itemMapper, AfterSaleMapper afterSaleMapper) {
        this.orderMapper = orderMapper;
        this.itemMapper = itemMapper;
        this.afterSaleMapper = afterSaleMapper;
    }

    public PageResult<OrderDtos.OrderView> list(int page, int size, String orderNo, String buyerName,
                                                String payStatus, String orderStatus) {
        LambdaQueryWrapper<OrderMain> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(orderNo)) {
            wrapper.like(OrderMain::getOrderNo, orderNo.trim());
        }
        if (StringUtils.hasText(buyerName)) {
            wrapper.like(OrderMain::getBuyerName, buyerName.trim());
        }
        if (StringUtils.hasText(payStatus)) {
            validatePayStatus(payStatus);
            wrapper.eq(OrderMain::getPayStatus, payStatus);
        }
        if (StringUtils.hasText(orderStatus)) {
            validateOrderStatus(orderStatus);
            wrapper.eq(OrderMain::getOrderStatus, orderStatus);
        }
        wrapper.orderByDesc(OrderMain::getId);
        Page<OrderMain> result = orderMapper.selectPage(new Page<>(page, size), wrapper);
        List<OrderDtos.OrderView> records = result.getRecords().stream()
                .map(order -> toView(order, List.of()))
                .toList();
        return new PageResult<>(records, result.getTotal(), page, size);
    }

    public OrderDtos.OrderView detail(Long id) {
        OrderMain order = requireOrder(id);
        return toView(order, itemsOf(order.getId()));
    }

    @Transactional
    public OrderDtos.OrderView create(OrderDtos.OrderRequest request) {
        validateHeader(request);
        validatePayAndOrderStatus(request.payStatus(), request.orderStatus());
        ComputedItems computed = computeItems(request.items());
        OrderMain order = new OrderMain();
        fillOrder(order, request, computed.total());
        order.setCreatedBy(AuthContext.get().id());
        order.setCreatedAt(LocalDateTime.now());
        order.setUpdatedAt(LocalDateTime.now());
        try {
            orderMapper.insert(order);
        } catch (DuplicateKeyException ex) {
            throw BusinessException.conflict("ORDER_NO_CONFLICT", "订单号已存在");
        }
        insertItems(order.getId(), computed.items());
        return detail(order.getId());
    }

    @Transactional
    public OrderDtos.OrderView update(Long id, OrderDtos.OrderRequest request) {
        OrderMain existing = orderMapper.selectByIdForUpdate(id);
        if (existing == null) {
            throw BusinessException.notFound("ORDER_NOT_FOUND", "订单不存在");
        }
        if ("CLOSED".equals(existing.getOrderStatus())) {
            throw BusinessException.badRequest("ORDER_CLOSED_IMMUTABLE", "已关闭的订单不能再修改");
        }
        if (StringUtils.hasText(request.orderNo()) && !existing.getOrderNo().equals(request.orderNo().trim())) {
            throw BusinessException.badRequest("ORDER_NO_IMMUTABLE", "订单号保存后不能修改");
        }
        validateHeader(request);
        validateOrderStatus(request.orderStatus());
        validatePayStatus(request.payStatus());
        validatePayAndOrderStatus(request.payStatus(), request.orderStatus());
        ComputedItems computed = computeItems(request.items());
        boolean hasOpenAfterSale = afterSaleMapper.selectCount(new LambdaQueryWrapper<AfterSale>()
                .eq(AfterSale::getOrderId, id)
                .ne(AfterSale::getStatus, "CLOSED")) > 0;
        boolean lockedFieldChanged = existing.getPaidAmount().compareTo(computed.total()) != 0
                || !existing.getPayStatus().equals(request.payStatus())
                || !existing.getOrderStatus().equals(request.orderStatus());
        if (hasOpenAfterSale && lockedFieldChanged) {
            throw BusinessException.badRequest("ORDER_AFTERSALE_LOCKED", "该订单存在未关闭售后，不能修改金额、支付状态或订单状态");
        }
        fillOrder(existing, request, computed.total());
        existing.setOrderNo(existing.getOrderNo());
        existing.setUpdatedAt(LocalDateTime.now());
        orderMapper.updateById(existing);
        itemMapper.delete(new LambdaQueryWrapper<OrderItem>().eq(OrderItem::getOrderId, id));
        insertItems(id, computed.items());
        return detail(id);
    }

    public OrderMain requireOrder(Long id) {
        OrderMain order = orderMapper.selectById(id);
        if (order == null) {
            throw BusinessException.notFound("ORDER_NOT_FOUND", "订单不存在");
        }
        return order;
    }

    public OrderMain requireByOrderNo(String orderNo) {
        OrderMain order = orderMapper.selectOne(new LambdaQueryWrapper<OrderMain>()
                .eq(OrderMain::getOrderNo, orderNo));
        if (order == null) {
            throw BusinessException.notFound("ORDER_NOT_FOUND", "订单不存在");
        }
        return order;
    }

    public OrderMain requireByOrderNoForTool(String orderNo) {
        return orderMapper.selectOne(new LambdaQueryWrapper<OrderMain>()
                .eq(OrderMain::getOrderNo, orderNo));
    }

    public List<OrderItem> itemsOf(Long orderId) {
        return itemMapper.selectList(new LambdaQueryWrapper<OrderItem>()
                .eq(OrderItem::getOrderId, orderId)
                .orderByAsc(OrderItem::getLineNo));
    }

    public OrderDtos.OrderView toView(OrderMain order, List<OrderItem> items) {
        return new OrderDtos.OrderView(order.getId(), order.getOrderNo(), order.getBuyerName(), order.getBuyerPhone(),
                order.getPayStatus(), order.getOrderStatus(), order.getPaidAmount(), order.getLogisticsNo(),
                order.getLogisticsStatus(), order.getRemark(), items.stream().map(OrderDtos.OrderItemView::from).toList(),
                order.getCreatedAt(), order.getUpdatedAt());
    }

    private void fillOrder(OrderMain order, OrderDtos.OrderRequest request, BigDecimal total) {
        order.setOrderNo(request.orderNo().trim());
        order.setBuyerName(request.buyerName().trim());
        order.setBuyerPhone(request.buyerPhone().trim());
        order.setPayStatus(request.payStatus());
        order.setOrderStatus(request.orderStatus());
        order.setPaidAmount(total);
        order.setLogisticsNo(trimToNull(request.logisticsNo()));
        order.setLogisticsStatus(trimToNull(request.logisticsStatus()));
        order.setRemark(trimToNull(request.remark()));
    }

    private void insertItems(Long orderId, List<OrderItem> items) {
        for (OrderItem item : items) {
            item.setOrderId(orderId);
            itemMapper.insert(item);
        }
    }

    private void validateHeader(OrderDtos.OrderRequest request) {
        if (request == null || !StringUtils.hasText(request.orderNo()) || !StringUtils.hasText(request.buyerName())
                || !StringUtils.hasText(request.buyerPhone()) || !StringUtils.hasText(request.payStatus())
                || !StringUtils.hasText(request.orderStatus())) {
            throw BusinessException.badRequest("ORDER_REQUIRED", "请完整填写订单信息");
        }
        validatePayStatus(request.payStatus());
        validateOrderStatus(request.orderStatus());
    }

    private void validatePayStatus(String status) {
        if (!PAY_STATUSES.contains(status)) {
            throw BusinessException.badRequest("PAY_STATUS_INVALID", "支付状态不正确");
        }
    }

    private void validateOrderStatus(String status) {
        if (!ORDER_STATUSES.contains(status)) {
            throw BusinessException.badRequest("ORDER_STATUS_INVALID", "订单状态不正确");
        }
    }

    private void validatePayAndOrderStatus(String payStatus, String orderStatus) {
        if ("UNPAID".equals(payStatus) && ("SHIPPED".equals(orderStatus) || "COMPLETED".equals(orderStatus))) {
            throw BusinessException.badRequest("ORDER_UNPAID_STATUS", "未支付订单不能改为已发货或已完成");
        }
    }

    private ComputedItems computeItems(List<OrderDtos.OrderItemRequest> requests) {
        if (requests == null || requests.isEmpty()) {
            throw BusinessException.badRequest("ORDER_ITEMS_REQUIRED", "订单至少需要一行商品");
        }
        List<OrderItem> items = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        int lineNo = 1;
        for (OrderDtos.OrderItemRequest request : requests) {
            if (request == null || !StringUtils.hasText(request.productName())) {
                throw BusinessException.badRequest("ORDER_PRODUCT_REQUIRED", "商品名称不能为空");
            }
            if (request.quantity() == null || request.quantity() <= 0) {
                throw BusinessException.badRequest("ORDER_QUANTITY_INVALID", "商品数量必须大于 0");
            }
            if (request.unitPrice() == null || request.unitPrice().compareTo(BigDecimal.ZERO) < 0) {
                throw BusinessException.badRequest("ORDER_PRICE_INVALID", "商品单价不能小于 0");
            }
            BigDecimal unitPrice = request.unitPrice().setScale(2, RoundingMode.HALF_UP);
            BigDecimal amount = unitPrice.multiply(BigDecimal.valueOf(request.quantity()))
                    .setScale(2, RoundingMode.HALF_UP);
            OrderItem item = new OrderItem();
            item.setLineNo(lineNo++);
            item.setProductName(request.productName().trim());
            item.setQuantity(request.quantity());
            item.setUnitPrice(unitPrice);
            item.setAmount(amount);
            items.add(item);
            total = total.add(amount).setScale(2, RoundingMode.HALF_UP);
        }
        return new ComputedItems(items, total);
    }

    private String trimToNull(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return value.trim();
    }

    private record ComputedItems(List<OrderItem> items, BigDecimal total) {
    }
}
