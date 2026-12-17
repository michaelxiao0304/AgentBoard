package com.board.domain.service;

import com.board.domain.DomainException;
import com.board.domain.entity.Task;
import com.board.domain.enums.TaskStatus;
import com.board.domain.repository.TaskRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Clock;
import java.time.Instant;

@Service
public class InterventionService {

    private final TaskRepository taskRepository;
    private final AuditService auditService;
    private final AgentReleaseService agentReleaseService;
    private final Clock clock;

    public InterventionService(TaskRepository taskRepository, AuditService auditService,
                               AgentReleaseService agentReleaseService, Clock clock) {
        this.taskRepository = taskRepository;
        this.auditService = auditService;
        this.agentReleaseService = agentReleaseService;
        this.clock = clock;
    }

    @Transactional
    public void answer(String taskId, String answer, String operator) {
        Task task = find(taskId);
        if (task.getStatus() != TaskStatus.BLOCKED) {
            throw new DomainException("TASK_NOT_BLOCKED", "task not awaiting answer: " + taskId);
        }
        task.answerQuestion(answer, clock.instant());
        taskRepository.save(task);
        auditService.record(taskId, task.getOwnerAgentId(), "QUESTION_ANSWERED", operator, answer);
    }

    @Transactional
    public void ask(String taskId, String agentId, String token, String question) {
        Task task = find(taskId);
        if (!agentId.equals(task.getOwnerAgentId()) || !token.equals(task.getClaimToken())) {
            throw new DomainException("INVALID_LEASE", "invalid lease for task: " + taskId);
        }
        task.askQuestion(question, clock.instant());
        taskRepository.save(task);
        auditService.record(taskId, agentId, "QUESTION_ASKED", agentId, question);
    }

    @Transactional
    public void terminate(String taskId, String reason, String operator) {
        Task task = find(taskId);
        if (task.getStatus() == TaskStatus.DONE || task.getStatus() == TaskStatus.TERMINATED) {
            throw new DomainException("TASK_ALREADY_FINAL", "task already final: " + taskId);
        }
        Instant now = clock.instant();
        String ownerAgentId = task.getOwnerAgentId();
        task.terminate(reason, now);
        task.clearLease();
        taskRepository.save(task);
        agentReleaseService.releaseIfIdle(ownerAgentId);
        auditService.record(taskId, ownerAgentId, "TASK_TERMINATED", operator, reason);
    }

    private Task find(String taskId) {
        return taskRepository.findById(taskId)
                .orElseThrow(() -> new DomainException("TASK_NOT_FOUND", "task not found: " + taskId));
    }
}
