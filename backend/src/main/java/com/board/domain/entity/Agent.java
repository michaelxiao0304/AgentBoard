package com.board.domain.entity;

import com.board.domain.enums.AgentStatus;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "agent")
public class Agent {

    @Id
    @Column(length = 64)
    private String id;

    @Column(nullable = false, length = 128)
    private String name;

    @Column(name = "cli_type", nullable = false, length = 64)
    private String cliType;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(columnDefinition = "TEXT")
    private String capabilities;

    @Column(name = "message_contract", columnDefinition = "TEXT")
    private String messageContract;

    @Column(name = "type_contracts", columnDefinition = "TEXT")
    private String typeContracts;

    @Column(name = "system_prompt", columnDefinition = "TEXT")
    private String systemPrompt;

    @Column(name = "cli_command", length = 128)
    private String cliCommand;

    @Column(name = "cli_path", length = 512)
    private String cliPath;

    @Column(name = "working_directory", length = 512)
    private String workingDirectory;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private AgentStatus status;

    @Column(name = "last_seen_at")
    private Instant lastSeenAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Version
    @Column(nullable = false)
    private long version;

    protected Agent() {
    }

    public Agent(String id, String name, String cliType, String description, String capabilities,
                 String messageContract, AgentStatus status, Instant createdAt) {
        this(id, name, cliType, description, capabilities, messageContract, null, null, status, createdAt);
    }

    public Agent(String id, String name, String cliType, String description, String capabilities,
                 String messageContract, String systemPrompt, String cliCommand,
                 AgentStatus status, Instant createdAt) {
        this(id, name, cliType, description, capabilities, messageContract,
                systemPrompt, cliCommand, null, status, createdAt);
    }

    public Agent(String id, String name, String cliType, String description, String capabilities,
                 String messageContract, String systemPrompt, String cliCommand, String cliPath,
                 AgentStatus status, Instant createdAt) {
        this(id, name, cliType, description, capabilities, messageContract,
                systemPrompt, cliCommand, cliPath, null, status, createdAt);
    }

    public Agent(String id, String name, String cliType, String description, String capabilities,
                 String messageContract, String systemPrompt, String cliCommand, String cliPath,
                 String workingDirectory, AgentStatus status, Instant createdAt) {
        this.id = id;
        this.name = name;
        this.cliType = cliType;
        this.description = description;
        this.capabilities = capabilities;
        this.messageContract = messageContract;
        this.systemPrompt = systemPrompt;
        this.cliCommand = cliCommand;
        this.cliPath = cliPath;
        this.workingDirectory = workingDirectory;
        this.status = status;
        this.createdAt = createdAt;
        this.lastSeenAt = createdAt;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getCliType() {
        return cliType;
    }

    public String getDescription() {
        return description;
    }

    public String getCapabilities() {
        return capabilities;
    }

    public String getMessageContract() {
        return messageContract;
    }

    public String getTypeContracts() {
        return typeContracts;
    }

    public String getSystemPrompt() {
        return systemPrompt;
    }

    public String getCliCommand() {
        return cliCommand;
    }

    public String getCliPath() {
        return cliPath;
    }

    public String getWorkingDirectory() {
        return workingDirectory;
    }

    public AgentStatus getStatus() {
        return status;
    }

    public Instant getLastSeenAt() {
        return lastSeenAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public long getVersion() {
        return version;
    }

    public void goOnline(Instant now) {
        this.status = AgentStatus.ONLINE;
        this.lastSeenAt = now;
    }

    public void markBusy(Instant now) {
        this.status = AgentStatus.BUSY;
        this.lastSeenAt = now;
    }

    public void goOffline(Instant now) {
        this.status = AgentStatus.OFFLINE;
        this.lastSeenAt = now;
    }

    public void heartbeat(Instant now) {
        this.lastSeenAt = now;
    }

    public void setCliPath(String cliPath) {
        this.cliPath = cliPath;
    }

    public void setWorkingDirectory(String workingDirectory) {
        this.workingDirectory = workingDirectory;
    }

    public void updateProfile(String description, String capabilities, String messageContract) {
        updateProfile(description, capabilities, messageContract, null);
    }

    public void updateProfile(String description, String capabilities, String messageContract,
                              String typeContracts) {
        if (description != null) {
            this.description = description;
        }
        if (capabilities != null) {
            this.capabilities = capabilities;
        }
        if (messageContract != null) {
            this.messageContract = messageContract;
        }
        if (typeContracts != null) {
            this.typeContracts = typeContracts;
        }
    }

    public void setTypeContracts(String typeContracts) {
        this.typeContracts = typeContracts;
    }

    public void update(String name, String cliType, String description, String capabilities,
                       String messageContract, String systemPrompt) {
        update(name, cliType, description, capabilities, messageContract, systemPrompt, null);
    }

    public void update(String name, String cliType, String description, String capabilities,
                       String messageContract, String systemPrompt, String workingDirectory) {
        update(name, cliType, description, capabilities, messageContract, systemPrompt,
                workingDirectory, null);
    }

    public void update(String name, String cliType, String description, String capabilities,
                       String messageContract, String systemPrompt, String workingDirectory,
                       String typeContracts) {
        if (name != null && !name.isBlank()) {
            this.name = name;
        }
        if (cliType != null && !cliType.isBlank()) {
            this.cliType = cliType;
        }
        if (description != null) {
            this.description = description;
        }
        if (capabilities != null) {
            this.capabilities = capabilities;
        }
        if (messageContract != null) {
            this.messageContract = messageContract;
        }
        if (systemPrompt != null) {
            this.systemPrompt = systemPrompt;
        }
        if (workingDirectory != null) {
            this.workingDirectory = workingDirectory;
        }
        if (typeContracts != null) {
            this.typeContracts = typeContracts;
        }
    }
}
