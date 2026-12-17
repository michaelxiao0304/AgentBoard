package com.board.domain.service;

import com.board.domain.DomainException;
import com.board.domain.entity.Agent;
import com.board.domain.entity.Task;
import com.board.domain.enums.AgentStatus;
import com.board.domain.enums.TaskStatus;
import com.board.domain.repository.AgentRepository;
import com.board.domain.repository.TaskRepository;
import com.board.domain.repository.TaskResultRepository;
import com.board.infrastructure.config.IdGenerator;
import com.board.infrastructure.config.LeaseProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

@Service
public class ClaimService {

    public static final List<TaskStatus> ACTIVE_STATES =
            List.of(TaskStatus.CLAIMED, TaskStatus.RUNNING, TaskStatus.BLOCKED);

    private final TaskRepository taskRepository;
    private final AgentRepository agentRepository;
    private final TaskResultRepository taskResultRepository;
    private final AuditService auditService;
    private final IdGenerator idGenerator;
    private final LeaseProperties leaseProperties;
    private final AgentReleaseService agentReleaseService;
    private final Clock clock;

    public ClaimService(TaskRepository taskRepository, AgentRepository agentRepository,
                        TaskResultRepository taskResultRepository, AuditService auditService,
                        IdGenerator idGenerator, LeaseProperties leaseProperties,
                        AgentReleaseService agentReleaseService, Clock clock) {
        this.taskRepository = taskRepository;
        this.agentRepository = agentRepository;
        this.taskResultRepository = taskResultRepository;
        this.auditService = auditService;
        this.idGenerator = idGenerator;
        this.leaseProperties = leaseProperties;
        this.agentReleaseService = agentReleaseService;
        this.clock = clock;
    }

    @Transactional
    public String claim(String taskId, String agentId) {
        Agent agent = agentRepository.findById(agentId)
                .orElseThrow(() -> new DomainException("AGENT_NOT_FOUND", "agent not found: " + agentId));
        AgentStatus status = agent.getStatus();
        if (status != AgentStatus.ONLINE && status != AgentStatus.BUSY) {
            throw new DomainException("AGENT_NOT_ACTIVE", "agent not active: " + agentId);
        }

        Task task = taskRepository.findById(taskId)
                .orElseThrow(() -> new DomainException("TASK_NOT_FOUND", "task not found: " + taskId));
        if (!TaskStatus.PENDING.equals(task.getStatus())) {
            throw new DomainException("TASK_NOT_CLAIMABLE", "task not claimable: " + taskId);
        }
        if (task.getParentTaskId() != null && !dependencyReady(task.getParentTaskId())) {
            throw new DomainException("DEPENDENCY_NOT_READY", "parent result not validated: " + taskId);
        }

        String token = idGenerator.next();
        Instant now = clock.instant();
        Instant expiry = now.plus(leaseProperties.getDuration());

        int affected = taskRepository.claimPending(taskId, agentId, token, expiry, now,
                TaskStatus.CLAIMED, TaskStatus.PENDING);
        if (affected != 1) {
            throw new DomainException("CLAIM_CONFLICT", "task already claimed: " + taskId);
        }

        agent.markBusy(now);
        agentRepository.save(agent);
        auditService.record(taskId, agentId, "CLAIM", agentId, "token=" + token);
        return token;
    }

    @Transactional
    public void start(String taskId, String agentId, String token) {
        Instant now = clock.instant();
        int affected = taskRepository.markRunning(taskId, agentId, token, now,
                TaskStatus.RUNNING, TaskStatus.CLAIMED);
        if (affected != 1) {
            throw new DomainException("INVALID_LEASE", "invalid lease for task: " + taskId);
        }
        auditService.record(taskId, agentId, "START", agentId, null);
    }

    @Transactional
    public void heartbeat(String taskId, String agentId, String token) {
        Instant now = clock.instant();
        Instant expiry = now.plus(leaseProperties.getDuration());
        int affected = taskRepository.renewLease(taskId, agentId, token, expiry, now, ACTIVE_STATES);
        if (affected != 1) {
            throw new DomainException("INVALID_LEASE", "invalid lease for task: " + taskId);
        }
        auditService.record(taskId, agentId, "HEARTBEAT", agentId, null);
    }

    @Transactional
    public int sweepExpired() {
        Instant now = clock.instant();
        List<String> expiredIds = taskRepository.findExpiredLeaseIds(now, ACTIVE_STATES);
        int requeued = 0;
        for (String id : expiredIds) {
            Task task = taskRepository.findById(id).orElse(null);
            if (task == null || task.getClaimToken() == null) {
                continue;
            }
            int affected = taskRepository.requeueExpired(id, task.getClaimToken(), now,
                    TaskStatus.PENDING, ACTIVE_STATES);
            if (affected == 1) {
                releaseOwner(task.getOwnerAgentId(), now);
                auditService.record(id, task.getOwnerAgentId(), "LEASE_EXPIRED", "system", "requeued");
                requeued++;
            }
        }
        return requeued;
    }

    private boolean dependencyReady(String parentTaskId) {
        Task parent = taskRepository.findById(parentTaskId).orElse(null);
        if (parent == null || !TaskStatus.DONE.equals(parent.getStatus())) {
            return false;
        }
        return taskResultRepository.findByTaskId(parentTaskId).stream()
                .anyMatch(result -> result.isSchemaValid());
    }

    private void releaseOwner(String agentId, Instant now) {
        agentReleaseService.releaseIfIdle(agentId);
    }
}
