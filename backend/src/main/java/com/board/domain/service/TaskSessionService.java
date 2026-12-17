package com.board.domain.service;

import com.board.domain.DomainException;
import com.board.domain.entity.Task;
import com.board.domain.repository.TaskRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Objects;

@Service
public class TaskSessionService {

    private final TaskRepository taskRepository;
    private final AuditService auditService;
    private final Clock clock;

    public TaskSessionService(TaskRepository taskRepository, AuditService auditService, Clock clock) {
        this.taskRepository = taskRepository;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional
    public Task bind(String taskId, String agentId, String token, String sessionId, String conversationId) {
        Task task = taskRepository.findById(taskId)
                .orElseThrow(() -> new DomainException("TASK_NOT_FOUND", "task not found: " + taskId));
        if (conversationId == null || conversationId.isBlank()) {
            throw new DomainException("SESSION_ID_REQUIRED", "conversationId is required: " + taskId);
        }
        if (task.getClaimToken() == null
                || !task.getClaimToken().equals(token)
                || !Objects.equals(task.getOwnerAgentId(), agentId)) {
            throw new DomainException("INVALID_LEASE", "invalid lease for task: " + taskId);
        }
        task.bindSession(sessionId, conversationId, clock.instant());
        taskRepository.save(task);
        auditService.record(taskId, agentId, "SESSION_BOUND", agentId, conversationId);
        return task;
    }
}
