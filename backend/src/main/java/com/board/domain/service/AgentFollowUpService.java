package com.board.domain.service;

import com.board.domain.DomainException;
import com.board.domain.entity.Task;
import com.board.domain.enums.TaskStatus;
import com.board.domain.repository.TaskRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

@Service
public class AgentFollowUpService {

    private static final int TITLE_MAX = 256;
    private static final int TYPE_MAX = 64;

    public record Created(Task task, boolean created) {}

    private final TaskRepository taskRepository;
    private final TaskService taskService;
    private final AuditService auditService;
    private final CapabilityTagService capabilityTagService;

    public AgentFollowUpService(TaskRepository taskRepository, TaskService taskService,
                                AuditService auditService, CapabilityTagService capabilityTagService) {
        this.taskRepository = taskRepository;
        this.taskService = taskService;
        this.auditService = auditService;
        this.capabilityTagService = capabilityTagService;
    }

    @Transactional
    public Created create(String parentTaskId, String agentId, String token,
                          String title, String taskType, String payload) {
        Task parent = taskRepository.findById(parentTaskId)
                .orElseThrow(() -> new DomainException("TASK_NOT_FOUND", "task not found: " + parentTaskId));
        if (parent.getStatus() != TaskStatus.CLAIMED && parent.getStatus() != TaskStatus.RUNNING) {
            throw new DomainException("TASK_NOT_ACTIVE",
                    "follow up can only be created while the task is running: " + parentTaskId);
        }
        if (parent.getClaimToken() == null
                || !parent.getClaimToken().equals(token)
                || !Objects.equals(parent.getOwnerAgentId(), agentId)) {
            throw new DomainException("INVALID_LEASE", "invalid lease for task: " + parentTaskId);
        }

        String type = normalizeType(taskType);
        List<String> known = capabilityTagService.list();
        if (!known.isEmpty() && !known.contains(type)) {
            throw new DomainException("TASK_TYPE_UNKNOWN",
                    "unknown taskType " + type + ", available: " + String.join(", ", known));
        }

        String resolvedTitle = resolveTitle(title, parent, type);
        for (Task child : taskRepository.findByParentTaskId(parentTaskId)) {
            if (child.getTaskType().equalsIgnoreCase(type) && child.getTitle().equals(resolvedTitle)) {
                return new Created(child, false);
            }
        }

        Task child = taskService.create(resolvedTitle, type, blankToNull(payload), null, parentTaskId, agentId);
        auditService.record(child.getId(), agentId, "AGENT_FOLLOW_UP_CREATED", agentId, "from " + parentTaskId);
        return new Created(child, true);
    }

    private static String normalizeType(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new DomainException("TASK_TYPE_REQUIRED", "taskType is required");
        }
        String type = raw.trim().toUpperCase();
        if (type.length() > TYPE_MAX) {
            throw new DomainException("TASK_TYPE_INVALID", "taskType too long: " + type);
        }
        return type;
    }

    private static String resolveTitle(String raw, Task parent, String type) {
        String title = raw == null || raw.isBlank() ? parent.getTitle() + " · " + type : raw.trim();
        return title.length() > TITLE_MAX ? title.substring(0, TITLE_MAX) : title;
    }

    private static String blankToNull(String raw) {
        return raw == null || raw.isBlank() ? null : raw.trim();
    }
}
