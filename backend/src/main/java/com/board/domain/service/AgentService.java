package com.board.domain.service;

import com.board.domain.DomainException;
import com.board.domain.entity.Agent;
import com.board.domain.enums.AgentStatus;
import com.board.domain.repository.AgentRepository;
import com.board.infrastructure.config.IdGenerator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

@Service
public class AgentService {

    private final AgentRepository agentRepository;
    private final AuditService auditService;
    private final IdGenerator idGenerator;
    private final Clock clock;

    public AgentService(AgentRepository agentRepository, AuditService auditService,
                        IdGenerator idGenerator, Clock clock) {
        this.agentRepository = agentRepository;
        this.auditService = auditService;
        this.idGenerator = idGenerator;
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
        Instant now = clock.instant();
        Agent agent = new Agent(idGenerator.next(), name, cliType, description,
                capabilities, messageContract, systemPrompt, cliCommand, cliPath,
                workingDirectory, AgentStatus.DISCOVERED, now);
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
        return register(name, cliType, description, capabilities, "{}",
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
        agentRepository.save(copy);
        auditService.record(null, copy.getId(), "AGENT_CLONED", source.getId(), copyName);
        return copy;
    }

    @Transactional
    public void goOnline(String agentId) {
        Agent agent = find(agentId);
        if (agent.getStatus() == AgentStatus.ONLINE || agent.getStatus() == AgentStatus.BUSY) {
            return;
        }
        agent.goOnline(clock.instant());
        agentRepository.save(agent);
        auditService.record(null, agentId, "AGENT_ONLINE", agentId, null);
    }

    @Transactional
    public void goOffline(String agentId) {
        Agent agent = find(agentId);
        agent.goOffline(clock.instant());
        agentRepository.save(agent);
        auditService.record(null, agentId, "AGENT_OFFLINE", agentId, null);
    }

    @Transactional
    public void heartbeat(String agentId) {
        Agent agent = find(agentId);
        agent.heartbeat(clock.instant());
        agentRepository.save(agent);
    }

    @Transactional
    public void update(String agentId, String name, String cliType, String description,
                       String capabilities, String messageContract, String systemPrompt,
                       String workingDirectory) {
        Agent agent = find(agentId);
        agent.update(name, cliType, description, capabilities, messageContract, systemPrompt, workingDirectory);
        agentRepository.save(agent);
    }

    @Transactional
    public void updateContract(String agentId, String description, String capabilities,
                               String messageContract) {
        Agent agent = find(agentId);
        agent.updateProfile(description, capabilities, messageContract);
        agentRepository.save(agent);
        auditService.record(null, agentId, "AGENT_CONTRACT_UPDATED", agentId, null);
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
