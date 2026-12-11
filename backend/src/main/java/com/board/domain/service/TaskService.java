package com.board.domain.service;

import com.board.domain.entity.Task;
import com.board.domain.enums.TaskStatus;
import com.board.domain.repository.TaskRepository;
import com.board.infrastructure.config.IdGenerator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Clock;
import java.time.Instant;

@Service
public class TaskService {

    private final TaskRepository taskRepository;
    private final LineageService lineageService;
    private final AuditService auditService;
    private final BroadcastService broadcastService;
    private final IdGenerator idGenerator;
    private final Clock clock;

    public TaskService(TaskRepository taskRepository, LineageService lineageService,
                       AuditService auditService, BroadcastService broadcastService,
                       IdGenerator idGenerator, Clock clock) {
        this.taskRepository = taskRepository;
        this.lineageService = lineageService;
        this.auditService = auditService;
        this.broadcastService = broadcastService;
        this.idGenerator = idGenerator;
        this.clock = clock;
    }

    @Transactional
    public Task create(String title, String taskType, String payload, String resultSchema,
                       String parentTaskId, String actor) {
        String id = idGenerator.next();
        lineageService.assertNoCycle(id, parentTaskId);
        Instant now = clock.instant();
        Task task = new Task(id, title, taskType, payload, resultSchema, parentTaskId,
                TaskStatus.PENDING, now);
        taskRepository.save(task);
        auditService.record(id, null, "TASK_CREATED", actor, taskType);
        broadcastService.broadcast(task);
        return task;
    }

    @Transactional
    public void reparent(String taskId, String parentTaskId, String actor) {
        Task task = taskRepository.findById(taskId)
                .orElseThrow(() -> new com.board.domain.DomainException(
                        "TASK_NOT_FOUND", "task not found: " + taskId));
        lineageService.assertNoCycle(taskId, parentTaskId);
        task.setParentTaskId(parentTaskId);
        taskRepository.save(task);
        auditService.record(taskId, null, "TASK_REPARENTED", actor, String.valueOf(parentTaskId));
    }
}
