package com.board.domain.service;

import com.board.domain.entity.Agent;
import com.board.domain.enums.AgentStatus;
import com.board.domain.enums.TaskStatus;
import com.board.domain.repository.AgentRepository;
import com.board.domain.repository.TaskRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Clock;
import java.util.List;

@Service
public class AgentReleaseService {

    public static final List<TaskStatus> IN_FLIGHT_STATES =
            List.of(TaskStatus.CLAIMED, TaskStatus.RUNNING, TaskStatus.BLOCKED);

    private final AgentRepository agentRepository;
    private final TaskRepository taskRepository;
    private final Clock clock;

    public AgentReleaseService(AgentRepository agentRepository, TaskRepository taskRepository, Clock clock) {
        this.agentRepository = agentRepository;
        this.taskRepository = taskRepository;
        this.clock = clock;
    }

    @Transactional
    public void releaseIfIdle(String agentId) {
        if (agentId == null) {
            return;
        }
        Agent agent = agentRepository.findById(agentId).orElse(null);
        if (agent == null || agent.getStatus() != AgentStatus.BUSY) {
            return;
        }
        long inFlight = taskRepository.countInFlightByOwnerAgentId(agentId, IN_FLIGHT_STATES);
        if (inFlight > 0) {
            return;
        }
        agent.goOnline(clock.instant());
        agentRepository.save(agent);
    }
}
