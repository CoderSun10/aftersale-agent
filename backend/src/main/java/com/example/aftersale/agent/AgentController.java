package com.example.aftersale.agent;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/agent")
public class AgentController {
    private final AgentService agentService;

    public AgentController(AgentService agentService) {
        this.agentService = agentService;
    }

    @PostMapping("/sessions")
    public AgentDtos.SessionView create(@RequestBody AgentDtos.CreateSessionRequest request) {
        return agentService.createSession(request);
    }

    @GetMapping("/orders/{orderId}/session")
    public AgentDtos.SessionView getOrCreateByOrder(@PathVariable Long orderId) {
        return agentService.getOrCreateByOrder(orderId);
    }

    @GetMapping("/sessions/by-order/{orderId}")
    public AgentDtos.SessionView getOrCreateByOrderAlias(@PathVariable Long orderId) {
        return agentService.getOrCreateByOrder(orderId);
    }

    @GetMapping("/sessions/{id}")
    public AgentDtos.SessionView detail(@PathVariable Long id) {
        return agentService.detail(id);
    }

    @PostMapping("/sessions/{id}/ask")
    public AgentDtos.AskResponse ask(@PathVariable Long id, @RequestBody AgentDtos.AskRequest request) {
        return agentService.ask(id, request);
    }
}
