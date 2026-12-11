package com.board.domain.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "channel_message")
public class ChannelMessage {

    @Id
    @Column(length = 64)
    private String id;

    @Column(name = "channel_type", nullable = false, length = 32)
    private String channelType;

    @Column(name = "external_id", length = 128)
    private String externalId;

    @Column(length = 128)
    private String sender;

    @Column(columnDefinition = "TEXT")
    private String content;

    @Column(nullable = false, length = 32)
    private String status;

    @Column(name = "task_id", length = 64)
    private String taskId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected ChannelMessage() {
    }

    public ChannelMessage(String id, String channelType, String externalId, String sender,
                          String content, String status, String taskId, Instant createdAt) {
        this.id = id;
        this.channelType = channelType;
        this.externalId = externalId;
        this.sender = sender;
        this.content = content;
        this.status = status;
        this.taskId = taskId;
        this.createdAt = createdAt;
    }

    public String getId() {
        return id;
    }

    public String getChannelType() {
        return channelType;
    }

    public String getExternalId() {
        return externalId;
    }

    public String getSender() {
        return sender;
    }

    public String getContent() {
        return content;
    }

    public String getStatus() {
        return status;
    }

    public String getTaskId() {
        return taskId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void linkTask(String taskId) {
        this.taskId = taskId;
        this.status = "LINKED";
    }
}
