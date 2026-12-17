package com.board.domain.service;

import com.board.domain.DomainException;
import com.board.domain.entity.Agent;
import com.board.domain.enums.AgentStatus;
import com.board.domain.repository.AgentRepository;
import com.board.infrastructure.config.AgentHeartbeatProperties;
import com.board.infrastructure.config.IdGenerator;
import com.board.infrastructure.worker.WorkerProcessManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

@Service
public class AgentService {

    public static final String DEFAULT_MESSAGE_CONTRACT =
            "{\"type\":\"object\",\"required\":[\"summary\"],\"properties\":{\"summary\":{\"type\":\"string\"}}}";

    private final AgentRepository agentRepository;
    private final AuditService auditService;
    private final IdGenerator idGenerator;
    private final TypeContractCodec typeContractCodec;
    private final AgentHeartbeatProperties agentHeartbeatProperties;
    private final WorkerProcessManager workerProcessManager;
    private final Clock clock;

    public AgentService(AgentRepository agentRepository, AuditService auditService,
                        IdGenerator idGenerator, TypeContractCodec typeContractCodec,
                        AgentHeartbeatProperties agentHeartbeatProperties,
                        WorkerProcessManager workerProcessManager, Clock clock) {
        this.agentRepository = agentRepository;
        this.auditService = auditService;
        this.idGenerator = idGenerator;
        this.typeContractCodec = typeContractCodec;
        this.agentHeartbeatProperties = agentHeartbeatProperties;
        this.workerProcessManager = workerProcessManager;
        this.clock = clock;
    }

    @Transactional
    public Agent register(String name, String cliType, String description,
                          String capabilities, String messageContract) {
        return register(name, cliType, description, capabilities, messageContract, null, null);
    }

    @Transactional
    public Agent register(String name, String cliType, String description,
                          String capabilities, String messageContract,
                          String systemPrompt, String cliCommand) {
        return register(name, cliType, description, capabilities, messageContract,
                systemPrompt, cliCommand, null);
    }

    @Transactional
    public Agent register(String name, String cliType, String description,
                          String capabilities, String messageContract,
                          String systemPrompt, String cliCommand, String cliPath) {
        return register(name, cliType, description, capabilities, messageContract,
                systemPrompt, cliCommand, cliPath, null);
    }

    @Transactional
    public Agent register(String name, String cliType, String description,
                          String capabilities, String messageContract,
                          String systemPrompt, String cliCommand, String cliPath,
                          String workingDirectory) {
        return register(name, cliType, description, capabilities, messageContract,
                systemPrompt, cliCommand, cliPath, workingDirectory, null);
    }

    @Transactional
    public Agent register(String name, String cliType, String description,
                          String capabilities, String messageContract,
                          String systemPrompt, String cliCommand, String cliPath,
                          String workingDirectory, String typeContracts) {
        Instant now = clock.instant();
        Agent agent = new Agent(idGenerator.next(), name, cliType, description,
                capabilities, messageContract, systemPrompt, cliCommand, cliPath,
                workingDirectory, AgentStatus.DISCOVERED, now);
        agent.setTypeContracts(typeContractCodec.normalize(typeContracts));
        agentRepository.save(agent);
        auditService.record(null, agent.getId(), "AGENT_REGISTERED", name, cliType);
        return agent;
    }

    @Transactional
    public Agent adopt(String command, String name, String cliType, String description,
                       String capabilities, String systemPrompt) {
        return adopt(command, name, cliType, description, capabilities, systemPrompt, null);
    }

    @Transactional
    public Agent adopt(String command, String name, String cliType, String description,
                       String capabilities, String systemPrompt, String cliPath) {
        return adopt(command, name, cliType, description, capabilities, systemPrompt, cliPath, null);
    }

    @Transactional
    public Agent adopt(String command, String name, String cliType, String description,
                       String capabilities, String systemPrompt, String cliPath,
                       String workingDirectory) {
        Agent existing = agentRepository.findFirstByCliCommand(command).orElse(null);
        if (existing != null) {
            return existing;
        }
        return register(name, cliType, description, capabilities, DEFAULT_MESSAGE_CONTRACT,
                systemPrompt, command, cliPath, workingDirectory);
    }

    @Transactional
    public void backfillCliPath(String command, String cliPath) {
        if (cliPath == null || cliPath.isBlank()) {
            return;
        }
        Agent agent = agentRepository.findFirstByCliCommand(command).orElse(null);
        if (agent == null || cliPath.equals(agent.getCliPath())) {
            return;
        }
        agent.setCliPath(cliPath);
        agentRepository.save(agent);
    }

    @Transactional
    public void backfillWorkingDirectory(String command, String workingDirectory) {
        if (workingDirectory == null || workingDirectory.isBlank()) {
            return;
        }
        Agent agent = agentRepository.findFirstByCliCommand(command).orElse(null);
        if (agent == null || workingDirectory.equals(agent.getWorkingDirectory())) {
            return;
        }
        agent.setWorkingDirectory(workingDirectory);
        agentRepository.save(agent);
    }


    @Transactional
    public Agent clone(String agentId, String name) {
        Agent source = find(agentId);
        String copyName = name != null && !name.isBlank() ? name : source.getName() + " 副本";
        Instant now = clock.instant();
        Agent copy = new Agent(idGenerator.next(), copyName, source.getCliType(),
                null, null, source.getMessageContract(),
                null, source.getCliCommand(), source.getCliPath(),
                source.getWorkingDirectory(), AgentStatus.DISCOVERED, now);
        copy.setTypeContracts(source.getTypeContracts());
        agentRepository.save(copy);
        auditService.record(null, copy.getId(), "AGENT_CLONED", source.getId(), copyName);
        return copy;
    }

    @Transactional
    public void goOnline(String agentId) {
        Agent agent = find(agentId);
        if (agent.getStatus() == AgentStatus.ONLINE || agent.getStatus() == AgentStatus.BUSY) {
            workerProcessManager.start(agentId, agent.getName());
            return;
        }
        agent.goOnline(clock.instant());
        agentRepository.save(agent);
        auditService.record(null, agentId, "AGENT_ONLINE", agentId, null);
        workerProcessManager.start(agentId, agent.getName());
    }

    @Transactional
    public void goOffline(String agentId) {
        Agent agent = find(agentId);
        agent.goOffline(clock.instant());
        agentRepository.save(agent);
        auditService.record(null, agentId, "AGENT_OFFLINE", agentId, null);
        workerProcessManager.stop(agentId);
    }

    @Transactional
    public void heartbeat(String agentId) {
        Agent agent = find(agentId);
        agent.heartbeat(clock.instant());
        agentRepository.save(agent);
    }

    @Transactional
    public List<Agent> resumeActive() {
        List<Agent> active = agentRepository.findByStatusIn(
                List.of(AgentStatus.ONLINE, AgentStatus.BUSY));
        Instant now = clock.instant();
        for (Agent agent : active) {
            agent.heartbeat(now);
            agentRepository.save(agent);
        }
        return active;
    }

    @Transactional
    public int sweepStale() {
        Instant cutoff = clock.instant().minus(agentHeartbeatProperties.getHeartbeatTimeout());
        List<Agent> stale = agentRepository.findStale(
                List.of(AgentStatus.ONLINE, AgentStatus.BUSY), cutoff);
        Instant now = clock.instant();
        for (Agent agent : stale) {
            agent.goOffline(now);
            agentRepository.save(agent);
            auditService.record(null, agent.getId(), "AGENT_HEARTBEAT_TIMEOUT", "system",
                    "lastSeenAt=" + agent.getLastSeenAt());
        }
        return stale.size();
    }

    @Transactional
    public void update(String agentId, String name, String cliType, String description,
                       String capabilities, String messageContract, String systemPrompt,
                       String workingDirectory) {
        update(agentId, name, cliType, description, capabilities, messageContract,
                systemPrompt, workingDirectory, null);
    }

    @Transactional
    public void update(String agentId, String name, String cliType, String description,
                       String capabilities, String messageContract, String systemPrompt,
                       String workingDirectory, String typeContracts) {
        Agent agent = find(agentId);
        agent.update(name, cliType, description, capabilities, messageContract, systemPrompt,
                workingDirectory, typeContractCodec.normalize(typeContracts));
        agentRepository.save(agent);
        auditService.record(null, agentId, "AGENT_UPDATED", agentId, null);
    }

    @Transactional
    public void update(String agentId, String name, String cliType, String description,
                       String capabilities, String messageContract, String systemPrompt) {
        Agent agent = find(agentId);
        agent.update(name, cliType, description, capabilities, messageContract, systemPrompt);
        agentRepository.save(agent);
        auditService.record(null, agentId, "AGENT_UPDATED", agentId, null);
    }

    public java.util.Optional<Agent> findFirstByCliCommand(String command) {
        return agentRepository.findFirstByCliCommand(command);
    }

    public Agent find(String agentId) {
        return agentRepository.findById(agentId)
                .orElseThrow(() -> new DomainException("AGENT_NOT_FOUND", "agent not found: " + agentId));
    }

    public List<Agent> list() {
        return agentRepository.findAll();
    }

    public List<Agent> byStatus(AgentStatus status) {
        return agentRepository.findByStatus(status);
    }
}
