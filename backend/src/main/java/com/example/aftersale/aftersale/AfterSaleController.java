package com.example.aftersale.aftersale;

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
@RequestMapping("/api/after-sales")
public class AfterSaleController {
    private final AfterSaleService afterSaleService;

    public AfterSaleController(AfterSaleService afterSaleService) {
        this.afterSaleService = afterSaleService;
    }

    @GetMapping
    public PageResult<AfterSaleDtos.AfterSaleView> list(@RequestParam(defaultValue = "1") int page,
                                                        @RequestParam(defaultValue = "10") int size,
                                                        @RequestParam(required = false) String orderNo,
                                                        @RequestParam(required = false) String type,
                                                        @RequestParam(required = false) String status) {
        return afterSaleService.list(page, Math.min(size, 100), orderNo, type, status);
    }

    @PostMapping("/drafts")
    public AfterSaleDtos.AfterSaleView createDraft(@RequestBody AfterSaleDtos.DraftRequest request) {
        return afterSaleService.createManualDraft(request);
    }

    @GetMapping("/{id}")
    public AfterSaleDtos.AfterSaleView detail(@PathVariable Long id) {
        return afterSaleService.detail(id);
    }

    @PutMapping("/{id}/draft")
    public AfterSaleDtos.AfterSaleView updateDraft(@PathVariable Long id,
                                                   @RequestBody AfterSaleDtos.DraftUpdateRequest request) {
        return afterSaleService.updateDraft(id, request);
    }

    @PostMapping("/{id}/submit")
    public AfterSaleDtos.AfterSaleView submit(@PathVariable Long id) {
        return afterSaleService.submit(id);
    }

    @PostMapping("/{id}/close")
    public AfterSaleDtos.AfterSaleView close(@PathVariable Long id) {
        return afterSaleService.close(id);
    }
}
