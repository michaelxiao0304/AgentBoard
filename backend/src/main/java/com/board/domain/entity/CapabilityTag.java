package com.board.domain.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "capability_tag")
public class CapabilityTag {

    @Id
    @Column(length = 64)
    private String name;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected CapabilityTag() {
    }

    public CapabilityTag(String name, Instant createdAt) {
        this.name = name;
        this.createdAt = createdAt;
    }

    public String getName() {
        return name;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
