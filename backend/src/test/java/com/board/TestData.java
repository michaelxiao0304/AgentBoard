package com.board;

import com.board.domain.entity.Agent;
import com.board.domain.entity.Task;
import com.board.domain.enums.AgentStatus;
import com.board.domain.enums.TaskStatus;
import com.board.domain.repository.AgentRepository;
import com.board.domain.repository.TaskRepository;
import org.springframework.stereotype.Component;
import java.time.Instant;

@Component
public class TestData {

    private final TaskRepository taskRepository;
    private final AgentRepository agentRepository;

    public TestData(TaskRepository taskRepository, AgentRepository agentRepository) {
        this.taskRepository = taskRepository;
        this.agentRepository = agentRepository;
    }

    public Task task(String id) {
        return task(id, null, null);
    }

    public Task task(String id, String parentId) {
        return task(id, parentId, null);
    }

    public Task task(String id, String parentId, String schema) {
        return task(id, parentId, schema, "GENERIC");
    }

    public Task task(String id, String parentId, String schema, String taskType) {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        Task task = new Task(id, "title-" + id, taskType, "{}", schema, parentId,
                TaskStatus.PENDING, now);
        return taskRepository.save(task);
    }

    public Agent agent(String id, AgentStatus status) {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        Agent agent = new Agent(id, "name-" + id, "CLAUDE_CODE", "desc", "[]", "{}", status, now);
        return agentRepository.save(agent);
    }
}
