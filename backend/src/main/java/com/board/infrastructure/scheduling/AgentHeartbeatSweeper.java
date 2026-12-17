package com.board.infrastructure.scheduling;

import com.board.domain.service.AgentService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class AgentHeartbeatSweeper {

    private final AgentService agentService;

    public AgentHeartbeatSweeper(AgentService agentService) {
        this.agentService = agentService;
    }

    @Scheduled(fixedDelayString = "${board.agent.sweep-interval-ms:5000}")
    public void sweep() {
        agentService.sweepStale();
    }
}
