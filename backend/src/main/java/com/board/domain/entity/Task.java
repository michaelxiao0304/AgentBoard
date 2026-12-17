package com.board.domain.entity;

import com.board.domain.enums.TaskStatus;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "task")
public class Task {

    @Id
    @Column(length = 64)
    private String id;

    @Column(nullable = false, length = 256)
    private String title;

    @Column(name = "task_type", nullable = false, length = 64)
    private String taskType;

    @Column(columnDefinition = "TEXT")
    private String payload;

    @Column(name = "result_schema", columnDefinition = "TEXT")
    private String resultSchema;

    @Column(name = "follow_up", columnDefinition = "TEXT")
    private String followUp;

    @Column(name = "parent_task_id", length = 64)
    private String parentTaskId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private TaskStatus status;

    @Column(name = "owner_agent_id", length = 64)
    private String ownerAgentId;

    @Column(name = "claim_token", length = 64)
    private String claimToken;

    @Column(name = "lease_expires_at")
    private Instant leaseExpiresAt;

    @Column(name = "heartbeat_at")
    private Instant heartbeatAt;

    @Column(name = "session_id", length = 128)
    private String sessionId;

    @Column(name = "conversation_id", length = 128)
    private String conversationId;

    @Column(columnDefinition = "TEXT")
    private String question;

    @Column(columnDefinition = "TEXT")
    private String answer;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(nullable = false)
    private long version;

    protected Task() {
    }

    public Task(String id, String title, String taskType, String payload, String resultSchema,
                String parentTaskId, TaskStatus status, Instant createdAt) {
        this.id = id;
        this.title = title;
        this.taskType = taskType;
        this.payload = payload;
        this.resultSchema = resultSchema;
        this.parentTaskId = parentTaskId;
        this.status = status;
        this.createdAt = createdAt;
        this.updatedAt = createdAt;
    }

    public String getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getTaskType() {
        return taskType;
    }

    public String getPayload() {
        return payload;
    }

    public String getResultSchema() {
        return resultSchema;
    }

    public String getFollowUp() {
        return followUp;
    }

    public void setFollowUp(String followUp) {
        this.followUp = followUp;
    }

    public String getParentTaskId() {
        return parentTaskId;
    }

    public void setParentTaskId(String parentTaskId) {
        this.parentTaskId = parentTaskId;
    }

    public TaskStatus getStatus() {
        return status;
    }

    public void setStatus(TaskStatus status) {
        this.status = status;
    }

    public String getOwnerAgentId() {
        return ownerAgentId;
    }

    public String getClaimToken() {
        return claimToken;
    }

    public Instant getLeaseExpiresAt() {
        return leaseExpiresAt;
    }

    public Instant getHeartbeatAt() {
        return heartbeatAt;
    }

    public String getSessionId() {
        return sessionId;
    }

    public String getConversationId() {
        return conversationId;
    }

    public String getQuestion() {
        return question;
    }

    public String getAnswer() {
        return answer;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public long getVersion() {
        return version;
    }

    public void markClaimed(String agentId, String token, Instant leaseExpiry, Instant now) {
        this.status = TaskStatus.CLAIMED;
        this.ownerAgentId = agentId;
        this.claimToken = token;
        this.leaseExpiresAt = leaseExpiry;
        this.heartbeatAt = now;
        this.updatedAt = now;
    }

    public void renewLease(Instant leaseExpiry, Instant now) {
        this.leaseExpiresAt = leaseExpiry;
        this.heartbeatAt = now;
        this.updatedAt = now;
    }

    public void markRunning(Instant now) {
        this.status = TaskStatus.RUNNING;
        this.updatedAt = now;
    }

    public void askQuestion(String question, Instant now) {
        this.status = TaskStatus.BLOCKED;
        this.question = question;
        this.answer = null;
        this.updatedAt = now;
    }

    public void answerQuestion(String answer, Instant now) {
        this.answer = answer;
        this.status = TaskStatus.RUNNING;
        this.updatedAt = now;
    }

    public void returnToPool(Instant now) {
        this.status = TaskStatus.PENDING;
        this.ownerAgentId = null;
        this.claimToken = null;
        this.leaseExpiresAt = null;
        this.heartbeatAt = null;
        this.sessionId = null;
        this.conversationId = null;
        this.updatedAt = now;
    }

    public void bindSession(String sessionId, String conversationId, Instant now) {
        this.sessionId = sessionId;
        this.conversationId = conversationId;
        this.updatedAt = now;
    }

    public void complete(Instant now) {
        this.status = TaskStatus.DONE;
        this.updatedAt = now;
    }

    public void fail(Instant now) {
        this.status = TaskStatus.FAILED;
        this.updatedAt = now;
    }

    public void terminate(String reason, Instant now) {
        this.status = TaskStatus.TERMINATED;
        this.answer = reason;
        this.updatedAt = now;
    }

    public void clearLease() {
        this.ownerAgentId = null;
        this.claimToken = null;
        this.leaseExpiresAt = null;
        this.heartbeatAt = null;
    }
}
