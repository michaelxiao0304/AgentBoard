package com.board.domain.service;

import com.board.domain.DomainException;
import com.board.domain.entity.Task;
import com.board.domain.repository.TaskRepository;
import org.springframework.stereotype.Service;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class LineageService {

    private final TaskRepository taskRepository;

    public LineageService(TaskRepository taskRepository) {
        this.taskRepository = taskRepository;
    }

    public void assertNoCycle(String taskId, String parentTaskId) {
        if (parentTaskId == null) {
            return;
        }
        if (parentTaskId.equals(taskId)) {
            throw new DomainException("CYCLE_DETECTED", "self-referential task: " + taskId);
        }
        Set<String> visited = new HashSet<>();
        String cursor = parentTaskId;
        while (cursor != null) {
            if (!visited.add(cursor)) {
                throw new DomainException("CYCLE_DETECTED", "cycle in lineage at: " + cursor);
            }
            if (cursor.equals(taskId)) {
                throw new DomainException("CYCLE_DETECTED", "cycle detected for task: " + taskId);
            }
            Task parent = taskRepository.findById(cursor).orElse(null);
            cursor = parent == null ? null : parent.getParentTaskId();
        }
    }

    public List<String> ancestors(String taskId) {
        List<String> chain = new ArrayList<>();
        Set<String> visited = new HashSet<>();
        Task task = taskRepository.findById(taskId).orElse(null);
        String cursor = task == null ? null : task.getParentTaskId();
        while (cursor != null && visited.add(cursor)) {
            chain.add(cursor);
            Task parent = taskRepository.findById(cursor).orElse(null);
            cursor = parent == null ? null : parent.getParentTaskId();
        }
        return chain;
    }

    public List<String> descendants(String taskId) {
        List<String> chain = new ArrayList<>();
        Set<String> visited = new HashSet<>();
        collectDescendants(taskId, chain, visited);
        return chain;
    }

    private void collectDescendants(String taskId, List<String> chain, Set<String> visited) {
        for (Task child : taskRepository.findByParentTaskId(taskId)) {
            if (visited.add(child.getId())) {
                chain.add(child.getId());
                collectDescendants(child.getId(), chain, visited);
            }
        }
    }
}
