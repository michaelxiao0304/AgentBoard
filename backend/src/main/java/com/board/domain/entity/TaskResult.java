package com.board.domain.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "task_result")
public class TaskResult {

    @Id
    @Column(length = 64)
    private String id;

    @Column(name = "task_id", nullable = false, length = 64)
    private String taskId;

    @Column(name = "agent_id", nullable = false, length = 64)
    private String agentId;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String payload;

    @Column(name = "schema_valid", nullable = false)
    private boolean schemaValid;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Version
    @Column(nullable = false)
    private long version;

    protected TaskResult() {
    }

    public TaskResult(String id, String taskId, String agentId, String payload,
                      boolean schemaValid, Instant createdAt) {
        this.id = id;
        this.taskId = taskId;
        this.agentId = agentId;
        this.payload = payload;
        this.schemaValid = schemaValid;
        this.createdAt = createdAt;
    }

    public String getId() {
        return id;
    }

    public String getTaskId() {
        return taskId;
    }

    public String getAgentId() {
        return agentId;
    }

    public String getPayload() {
        return payload;
    }

    public boolean isSchemaValid() {
        return schemaValid;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
