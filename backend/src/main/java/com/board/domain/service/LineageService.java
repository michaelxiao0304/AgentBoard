package com.board.domain.service;

import com.board.domain.DomainException;
import com.board.domain.repository.TaskRepository;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
public class LineageService {

    private final TaskRepository taskRepository;

    public LineageService(TaskRepository taskRepository) {
        this.taskRepository = taskRepository;
    }

    public void assertParentExists(String parentTaskId) {
        if (parentTaskId == null) {
            return;
        }
        if (!taskRepository.existsById(parentTaskId)) {
            throw new DomainException("PARENT_TASK_NOT_FOUND", "parent task not found: " + parentTaskId);
        }
    }

    public void assertNoCycle(String taskId, String parentTaskId) {
        if (parentTaskId == null) {
            return;
        }
        if (parentTaskId.equals(taskId)) {
            throw new DomainException("CYCLE_DETECTED", "self-referential task: " + taskId);
        }
        if (taskRepository.countAncestorMatches(parentTaskId, taskId) > 0) {
            throw new DomainException("CYCLE_DETECTED", "cycle detected for task: " + taskId);
        }
    }

    public List<String> ancestors(String taskId) {
        return taskRepository.findAncestorIds(taskId);
    }

    public List<String> descendants(String taskId) {
        return taskRepository.findDescendantIds(taskId);
    }

    public List<com.board.api.TaskSummary> summaries(List<String> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        java.util.Map<String, com.board.api.TaskSummary> byId = new java.util.HashMap<>();
        for (com.board.api.TaskSummary summary : taskRepository.findSummariesByIdIn(ids)) {
            byId.put(summary.id(), summary);
        }
        return ids.stream().map(byId::get).filter(java.util.Objects::nonNull).toList();
    }
}
