package com.example.aftersale.order;

import com.example.aftersale.common.PageResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/orders")
public class OrderController {
    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @GetMapping
    public PageResult<OrderDtos.OrderView> list(@RequestParam(defaultValue = "1") int page,
                                                @RequestParam(defaultValue = "10") int size,
                                                @RequestParam(required = false) String orderNo,
                                                @RequestParam(required = false) String buyerName,
                                                @RequestParam(required = false) String payStatus,
                                                @RequestParam(required = false) String orderStatus) {
        return orderService.list(page, Math.min(size, 100), orderNo, buyerName, payStatus, orderStatus);
    }

    @PostMapping
    public OrderDtos.OrderView create(@RequestBody OrderDtos.OrderRequest request) {
        return orderService.create(request);
    }

    @GetMapping("/{id}")
    public OrderDtos.OrderView detail(@PathVariable Long id) {
        return orderService.detail(id);
    }

    @PutMapping("/{id}")
    public OrderDtos.OrderView update(@PathVariable Long id, @RequestBody OrderDtos.OrderRequest request) {
        return orderService.update(id, request);
    }
}
