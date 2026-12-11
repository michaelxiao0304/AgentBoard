package com.board.domain.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "channel_subscription")
public class ChannelSubscription {

    @Id
    @Column(length = 64)
    private String id;

    @Column(name = "channel_type", nullable = false, length = 32)
    private String channelType;

    @Column(name = "agent_id", nullable = false, length = 64)
    private String agentId;

    @Column(name = "task_types", columnDefinition = "TEXT")
    private String taskTypes;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected ChannelSubscription() {
    }

    public ChannelSubscription(String id, String channelType, String agentId,
                               String taskTypes, Instant createdAt) {
        this.id = id;
        this.channelType = channelType;
        this.agentId = agentId;
        this.taskTypes = taskTypes;
        this.createdAt = createdAt;
    }

    public String getId() {
        return id;
    }

    public String getChannelType() {
        return channelType;
    }

    public String getAgentId() {
        return agentId;
    }

    public String getTaskTypes() {
        return taskTypes;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
