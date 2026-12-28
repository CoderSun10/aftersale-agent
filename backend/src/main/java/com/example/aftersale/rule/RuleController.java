package com.example.aftersale.rule;

import com.example.aftersale.auth.AuthContext;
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
@RequestMapping("/api")
public class RuleController {
    private final RuleService ruleService;

    public RuleController(RuleService ruleService) {
        this.ruleService = ruleService;
    }

    @GetMapping("/rules")
    public PageResult<RuleDtos.RuleView> list(@RequestParam(defaultValue = "1") int page,
                                              @RequestParam(defaultValue = "10") int size,
                                              @RequestParam(required = false) String title,
                                              @RequestParam(required = false) String status) {
        AuthContext.requireAdmin();
        return ruleService.list(page, Math.min(size, 100), title, status);
    }

    @PostMapping("/rules")
    public RuleDtos.RuleView create(@RequestBody RuleDtos.RuleRequest request) {
        AuthContext.requireAdmin();
        return ruleService.create(request);
    }

    @GetMapping("/rules/{id}")
    public RuleDtos.RuleView detail(@PathVariable Long id) {
        AuthContext.requireAdmin();
        return ruleService.detail(id);
    }

    @PutMapping("/rules/{id}")
    public RuleDtos.RuleView update(@PathVariable Long id, @RequestBody RuleDtos.RuleRequest request) {
        AuthContext.requireAdmin();
        return ruleService.update(id, request);
    }

    @GetMapping("/rule-segments/{id}")
    public RuleDtos.SegmentSourceView segmentSource(@PathVariable Long id) {
        return ruleService.segmentSource(id);
    }
}
