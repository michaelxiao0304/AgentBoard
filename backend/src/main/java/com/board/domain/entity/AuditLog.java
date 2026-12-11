package com.board.domain.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "audit_log")
public class AuditLog {

    @Id
    @Column(length = 64)
    private String id;

    @Column(name = "task_id", length = 64)
    private String taskId;

    @Column(name = "agent_id", length = 64)
    private String agentId;

    @Column(nullable = false, length = 64)
    private String action;

    @Column(nullable = false, length = 64)
    private String actor;

    @Column(columnDefinition = "TEXT")
    private String detail;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AuditLog() {
    }

    public AuditLog(String id, String taskId, String agentId, String action,
                    String actor, String detail, Instant createdAt) {
        this.id = id;
        this.taskId = taskId;
        this.agentId = agentId;
        this.action = action;
        this.actor = actor;
        this.detail = detail;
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

    public String getAction() {
        return action;
    }

    public String getActor() {
        return actor;
    }

    public String getDetail() {
        return detail;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
