package com.board.domain.service;

import com.board.domain.DomainException;
import com.board.domain.entity.Task;
import com.board.domain.enums.TaskStatus;
import com.board.domain.repository.TaskRepository;
import com.board.domain.repository.TaskResultRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
public class TaskDeletionService {

    public static final List<TaskStatus> ACTIVE_STATES =
            List.of(TaskStatus.CLAIMED, TaskStatus.RUNNING, TaskStatus.BLOCKED);

    private final TaskRepository taskRepository;
    private final TaskResultRepository resultRepository;
    private final AuditService auditService;
    private final AgentReleaseService agentReleaseService;

    public TaskDeletionService(TaskRepository taskRepository, TaskResultRepository resultRepository,
                               AuditService auditService, AgentReleaseService agentReleaseService) {
        this.taskRepository = taskRepository;
        this.resultRepository = resultRepository;
        this.auditService = auditService;
        this.agentReleaseService = agentReleaseService;
    }

    @Transactional
    public int delete(String taskId, String operator) {
        return deleteAll(List.of(taskId), operator);
    }

    @Transactional
    public int deleteAll(List<String> taskIds, String operator) {
        if (taskIds == null || taskIds.isEmpty()) {
            throw new DomainException("TASK_IDS_REQUIRED", "taskIds is required");
        }
        Set<String> roots = new LinkedHashSet<>(taskIds);
        for (String root : roots) {
            if (!taskRepository.existsById(root)) {
                throw new DomainException("TASK_NOT_FOUND", "task not found: " + root);
            }
        }

        Set<String> ids = new LinkedHashSet<>();
        for (String root : roots) {
            ids.addAll(taskRepository.findDescendantIds(root));
            ids.add(root);
        }

        List<Task> subtree = taskRepository.findAllByIdIn(List.copyOf(ids));
        List<String> active = new ArrayList<>();
        Set<String> owners = new LinkedHashSet<>();
        for (Task task : subtree) {
            if (ACTIVE_STATES.contains(task.getStatus())) {
                active.add(task.getId());
            }
            if (task.getOwnerAgentId() != null) {
                owners.add(task.getOwnerAgentId());
            }
        }
        if (!active.isEmpty()) {
            throw new DomainException("TASK_ACTIVE",
                    "task or descendant still in flight: " + String.join(",", active));
        }

        List<String> targets = List.copyOf(ids);
        resultRepository.deleteByTaskIdIn(targets);
        taskRepository.detachParents(targets);
        taskRepository.deleteAllByIdIn(targets);

        for (String root : roots) {
            auditService.record(root, null, "TASK_DELETED", operator,
                    "removed " + targets.size() + " task(s)");
        }

        for (String owner : owners) {
            agentReleaseService.releaseIfIdle(owner);
        }
        return targets.size();
    }
}
