package com.board.domain.service;

import com.board.domain.DomainException;
import com.board.domain.entity.Task;
import com.board.domain.entity.TaskResult;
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
    private final ContractResolver contractResolver;
    private final LineageService lineageService;
    private final AuditService auditService;
    private final IdGenerator idGenerator;
    private final AgentReleaseService agentReleaseService;
    private final TaskService taskService;
    private final FollowUpCodec followUpCodec;
    private final Clock clock;

    public ResultService(TaskRepository taskRepository, AgentRepository agentRepository,
                         TaskResultRepository resultRepository, ContractValidator contractValidator,
                         ContractResolver contractResolver,
                         LineageService lineageService, AuditService auditService,
                         IdGenerator idGenerator, AgentReleaseService agentReleaseService,
                         TaskService taskService, FollowUpCodec followUpCodec, Clock clock) {
        this.taskRepository = taskRepository;
        this.agentRepository = agentRepository;
        this.resultRepository = resultRepository;
        this.contractValidator = contractValidator;
        this.contractResolver = contractResolver;
        this.lineageService = lineageService;
        this.auditService = auditService;
        this.idGenerator = idGenerator;
        this.agentReleaseService = agentReleaseService;
        this.taskService = taskService;
        this.followUpCodec = followUpCodec;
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

        String schema = contractResolver.resolve(task).schema();
        List<String> violations = schema == null
                ? contractValidator.validatePayloadOnly(payload)
                : contractValidator.validate(schema, payload);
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

        if (valid) {
            spawnFollowUp(task);
        }

        agentReleaseService.releaseIfIdle(agentId);
        return result;
    }

    private void spawnFollowUp(Task task) {
        FollowUpSpec spec = followUpCodec.parse(task.getFollowUp()).orElse(null);
        if (spec == null) {
            return;
        }
        boolean alreadySpawned = taskRepository.findByParentTaskId(task.getId()).stream()
                .anyMatch(child -> child.getTaskType().equalsIgnoreCase(spec.taskType()));
        if (alreadySpawned) {
            return;
        }
        String title = spec.title() != null ? spec.title() : task.getTitle() + " · " + spec.taskType();
        Task child = taskService.create(title, spec.taskType(), spec.payload(), null,
                task.getId(), "system");
        auditService.record(child.getId(), null, "FOLLOW_UP_SPAWNED", "system",
                "from " + task.getId());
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
