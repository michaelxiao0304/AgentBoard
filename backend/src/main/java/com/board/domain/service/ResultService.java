package com.board.domain.service;

import com.board.domain.DomainException;
import com.board.domain.entity.Agent;
import com.board.domain.entity.Task;
import com.board.domain.entity.TaskResult;
import com.board.domain.enums.AgentStatus;
import com.board.domain.enums.TaskStatus;
import com.board.domain.repository.AgentRepository;
import com.board.domain.repository.TaskRepository;
import com.board.domain.repository.TaskResultRepository;
import com.board.infrastructure.config.IdGenerator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

@Service
public class ResultService {

    private final TaskRepository taskRepository;
    private final AgentRepository agentRepository;
    private final TaskResultRepository resultRepository;
    private final ContractValidator contractValidator;
    private final LineageService lineageService;
    private final AuditService auditService;
    private final IdGenerator idGenerator;
    private final Clock clock;

    public ResultService(TaskRepository taskRepository, AgentRepository agentRepository,
                         TaskResultRepository resultRepository, ContractValidator contractValidator,
                         LineageService lineageService, AuditService auditService,
                         IdGenerator idGenerator, Clock clock) {
        this.taskRepository = taskRepository;
        this.agentRepository = agentRepository;
        this.resultRepository = resultRepository;
        this.contractValidator = contractValidator;
        this.lineageService = lineageService;
        this.auditService = auditService;
        this.idGenerator = idGenerator;
        this.clock = clock;
    }

    @Transactional
    public TaskResult submit(String taskId, String agentId, String token, String payload) {
        Task task = taskRepository.findById(taskId)
                .orElseThrow(() -> new DomainException("TASK_NOT_FOUND", "task not found: " + taskId));
        if (task.getStatus() != TaskStatus.RUNNING && task.getStatus() != TaskStatus.CLAIMED) {
            throw new DomainException("TASK_NOT_RUNNING", "task not running: " + taskId);
        }
        if (!agentId.equals(task.getOwnerAgentId()) || !token.equals(task.getClaimToken())) {
            throw new DomainException("INVALID_LEASE", "invalid lease for task: " + taskId);
        }

        List<String> violations = contractValidator.validate(task.getResultSchema(), payload);
        boolean valid = violations.isEmpty();

        Instant now = clock.instant();
        TaskResult result = new TaskResult(idGenerator.next(), taskId, agentId, payload, valid, now);
        resultRepository.save(result);

        if (valid) {
            task.complete(now);
            auditService.record(taskId, agentId, "RESULT_ACCEPTED", agentId, null);
        } else {
            task.fail(now);
            cascadeBlock(taskId, now, String.join("; ", violations));
            auditService.record(taskId, agentId, "RESULT_REJECTED", agentId,
                    String.join("; ", violations));
        }
        taskRepository.save(task);

        Agent agent = agentRepository.findById(agentId).orElse(null);
        if (agent != null) {
            agent.goOnline(now);
            agentRepository.save(agent);
        }
        return result;
    }

    private void cascadeBlock(String taskId, Instant now, String reason) {
        for (String descendantId : lineageService.descendants(taskId)) {
            Task descendant = taskRepository.findById(descendantId).orElse(null);
            if (descendant != null && descendant.getStatus() == TaskStatus.PENDING) {
                descendant.terminate("upstream result rejected: " + reason, now);
                taskRepository.save(descendant);
                auditService.record(descendantId, null, "CASCADE_BLOCKED", "system", reason);
            }
        }
    }
}
