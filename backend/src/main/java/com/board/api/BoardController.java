package com.board.api;

import com.board.channel.ChannelAdapter;
import com.board.channel.ChannelService;
import com.board.domain.entity.Agent;
import com.board.domain.entity.Task;
import com.board.domain.entity.TaskResult;
import com.board.domain.repository.AgentRepository;
import com.board.domain.repository.AuditLogRepository;
import com.board.domain.repository.ChannelSubscriptionRepository;
import com.board.domain.repository.TaskRepository;
import com.board.domain.repository.TaskResultRepository;
import com.board.domain.service.*;
import com.board.infrastructure.config.CliProtocolProperties;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
@CrossOrigin(origins = "*")
public class BoardController {

    private final TaskRepository taskRepository;
    private final AgentRepository agentRepository;
    private final TaskResultRepository resultRepository;
    private final AuditLogRepository auditLogRepository;
    private final ChannelSubscriptionRepository subscriptionRepository;
    private final TaskService taskService;
    private final ClaimService claimService;
    private final ResultService resultService;
    private final AgentService agentService;
    private final InterventionService interventionService;
    private final TaskDeletionService taskDeletionService;
    private final TaskSessionService taskSessionService;
    private final AgentFollowUpService agentFollowUpService;
    private final ContractResolver contractResolver;
    private final SubscriptionService subscriptionService;
    private final LineageService lineageService;
    private final ChannelService channelService;
    private final AgentDiscoveryService agentDiscoveryService;
    private final CliAgentGateway cliAgentGateway;
    private final CliProtocolProperties cliProtocolProperties;
    private final CapabilityTagService capabilityTagService;

    public BoardController(TaskRepository taskRepository, AgentRepository agentRepository,
                           TaskResultRepository resultRepository, AuditLogRepository auditLogRepository,
                           ChannelSubscriptionRepository subscriptionRepository,
                           TaskService taskService, ClaimService claimService, ResultService resultService,
                           AgentService agentService, InterventionService interventionService,
                           TaskDeletionService taskDeletionService,
                           TaskSessionService taskSessionService,
                           AgentFollowUpService agentFollowUpService, ContractResolver contractResolver,
                           SubscriptionService subscriptionService, LineageService lineageService,
                           ChannelService channelService, AgentDiscoveryService agentDiscoveryService,
                           CliAgentGateway cliAgentGateway, CliProtocolProperties cliProtocolProperties,
                           CapabilityTagService capabilityTagService) {
        this.taskRepository = taskRepository;
        this.agentRepository = agentRepository;
        this.resultRepository = resultRepository;
        this.auditLogRepository = auditLogRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.taskService = taskService;
        this.claimService = claimService;
        this.resultService = resultService;
        this.agentService = agentService;
        this.interventionService = interventionService;
        this.taskDeletionService = taskDeletionService;
        this.taskSessionService = taskSessionService;
        this.agentFollowUpService = agentFollowUpService;
        this.contractResolver = contractResolver;
        this.subscriptionService = subscriptionService;
        this.lineageService = lineageService;
        this.channelService = channelService;
        this.agentDiscoveryService = agentDiscoveryService;
        this.cliAgentGateway = cliAgentGateway;
        this.cliProtocolProperties = cliProtocolProperties;
        this.capabilityTagService = capabilityTagService;
    }

    public record CreateTaskRequest(String title, String taskType, String payload,
                                    String resultSchema, String parentTaskId, String actor,
                                    String followUp) {}
    public record AgentFollowUpRequest(String agentId, String token, String title,
                                       String taskType, String payload) {}
    public record BatchDeleteRequest(List<String> taskIds, String operator) {}
    public record ClaimRequest(String agentId) {}
    public record StartRequest(String agentId, String token) {}
    public record HeartbeatRequest(String agentId, String token) {}
    public record SubmitResultRequest(String agentId, String token, String payload) {}
    public record RegisterAgentRequest(String name, String cliType, String description,
                                       String capabilities, String messageContract,
                                       String systemPrompt, String cliCommand, String workingDirectory,
                                       String typeContracts) {}
    public record AdoptAgentRequest(String command) {}
    public record CloneAgentRequest(String name) {}
    public record CliSendRequest(String message) {}
    public record UpdateAgentRequest(String name, String cliType, String description,
                                     String capabilities, String messageContract, String systemPrompt,
                                     String workingDirectory, String typeContracts) {}
    public record SubscribeRequest(String channelType, String agentId, List<String> taskTypes) {}
    public record AnswerRequest(String answer, String operator) {}
    public record AskRequest(String agentId, String token, String question) {}
    public record TerminateRequest(String reason, String operator) {}
    public record BindSessionRequest(String agentId, String token, String sessionId, String conversationId) {}
    public record InboundRequest(String externalId, String sender, String content, String signature) {}
    public record CapabilityTagRequest(String name) {}

    @PostMapping("/tasks")
    public Task createTask(@RequestBody CreateTaskRequest req) {
        return taskService.create(req.title(), req.taskType(), req.payload(),
                req.resultSchema(), req.parentTaskId(), req.actor(), req.followUp());
    }

    @PostMapping("/tasks/{id}/follow-ups")
    public ResponseEntity<Map<String, Object>> agentFollowUp(@PathVariable String id,
                                                             @RequestBody AgentFollowUpRequest req) {
        AgentFollowUpService.Created created = agentFollowUpService.create(id, req.agentId(), req.token(),
                req.title(), req.taskType(), req.payload());
        Task task = created.task();
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("id", task.getId());
        body.put("title", task.getTitle());
        body.put("taskType", task.getTaskType());
        body.put("status", task.getStatus().name());
        body.put("parentTaskId", task.getParentTaskId());
        body.put("created", created.created());
        return ResponseEntity.status(created.created()
                ? org.springframework.http.HttpStatus.CREATED
                : org.springframework.http.HttpStatus.OK).body(body);
    }

    @GetMapping("/tasks")
    public List<TaskSummary> listTasks() {
        return taskRepository.findSummaries();
    }

    @GetMapping("/tasks/{id}")
    public Task getTask(@PathVariable String id) {
        return taskRepository.findById(id).orElseThrow();
    }

    @PostMapping("/tasks/{id}/claim")
    public Map<String, String> claim(@PathVariable String id, @RequestBody ClaimRequest req) {
        return Map.of("token", claimService.claim(id, req.agentId()));
    }

    @PostMapping("/tasks/{id}/start")
    public void start(@PathVariable String id, @RequestBody StartRequest req) {
        claimService.start(id, req.agentId(), req.token());
    }

    @PostMapping("/tasks/{id}/heartbeat")
    public void heartbeat(@PathVariable String id, @RequestBody HeartbeatRequest req) {
        claimService.heartbeat(id, req.agentId(), req.token());
    }

    @PostMapping("/tasks/{id}/result")
    public TaskResult submitResult(@PathVariable String id, @RequestBody SubmitResultRequest req) {
        return resultService.submit(id, req.agentId(), req.token(), req.payload());
    }

    @GetMapping("/tasks/{id}/results")
    public List<TaskResult> results(@PathVariable String id) {
        return resultRepository.findByTaskId(id);
    }

    @GetMapping("/tasks/{id}/lineage")
    public Map<String, Object> lineage(@PathVariable String id) {
        List<String> ancestors = lineageService.ancestors(id);
        List<String> descendants = lineageService.descendants(id);
        List<String> ids = java.util.stream.Stream.concat(ancestors.stream(), descendants.stream())
                .distinct().toList();
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("ancestors", ancestors);
        body.put("descendants", descendants);
        body.put("nodes", lineageService.summaries(ids));
        return body;
    }

    @GetMapping("/tasks/{id}/contract")
    public ContractResolver.Resolved contract(@PathVariable String id) {
        Task task = taskRepository.findById(id)
                .orElseThrow(() -> new com.board.domain.DomainException("TASK_NOT_FOUND", "task not found: " + id));
        return contractResolver.resolve(task);
    }

    @PostMapping("/tasks/{id}/session")
    public Task bindSession(@PathVariable String id, @RequestBody BindSessionRequest req) {
        return taskSessionService.bind(id, req.agentId(), req.token(),
                req.sessionId(), req.conversationId());
    }

    @GetMapping("/tasks/{id}/audit")
    public List<com.board.domain.entity.AuditLog> audit(@PathVariable String id) {
        return auditLogRepository.findByTaskIdOrderByCreatedAtAsc(id);
    }

    @PostMapping("/tasks/{id}/ask")
    public void ask(@PathVariable String id, @RequestBody AskRequest req) {
        interventionService.ask(id, req.agentId(), req.token(), req.question());
    }

    @PostMapping("/tasks/{id}/answer")
    public void answer(@PathVariable String id, @RequestBody AnswerRequest req) {
        interventionService.answer(id, req.answer(), req.operator());
    }

    @PostMapping("/tasks/{id}/terminate")
    public void terminate(@PathVariable String id, @RequestBody TerminateRequest req) {
        interventionService.terminate(id, req.reason(), req.operator());
    }

    @DeleteMapping("/tasks/{id}")
    public ResponseEntity<Void> deleteTask(@PathVariable String id,
                                           @RequestParam(defaultValue = "human") String operator) {
        taskDeletionService.delete(id, operator);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/tasks/batch-delete")
    public Map<String, Object> batchDeleteTasks(@RequestBody BatchDeleteRequest req) {
        String operator = req.operator() == null || req.operator().isBlank() ? "human" : req.operator();
        int removed = taskDeletionService.deleteAll(req.taskIds(), operator);
        return Map.of("removed", removed);
    }

    @GetMapping("/agents")
    public List<Agent> listAgents() {
        return agentService.list();
    }

    @PostMapping("/agents/register")
    public Agent registerAgent(@RequestBody RegisterAgentRequest req) {
        return agentService.register(req.name(), req.cliType(), req.description(),
                req.capabilities(), req.messageContract(), req.systemPrompt(),
                req.cliCommand(), null, req.workingDirectory(), req.typeContracts());
    }

    @GetMapping("/agents/discover")
    public List<AgentDiscoveryService.DiscoveredAgent> discoverAgents() {
        return agentDiscoveryService.discover();
    }

    @PostMapping("/agents/adopt")
    public Agent adoptAgent(@RequestBody AdoptAgentRequest req) {
        AgentDiscoveryService.KnownCli known = agentDiscoveryService.known(req.command())
                .orElseThrow(() -> new com.board.domain.DomainException("CLI_NOT_KNOWN", "unknown cli: " + req.command()));
        return agentService.adopt(known.command(), known.displayName(), known.cliType(),
                known.description(), known.defaultCapabilities(), known.defaultSystemPrompt(),
                null, known.defaultWorkingDirectory());
    }

    @PutMapping("/agents/{id}")
    public void updateAgent(@PathVariable String id, @RequestBody UpdateAgentRequest req) {
        agentService.update(id, req.name(), req.cliType(), req.description(),
                req.capabilities(), req.messageContract(), req.systemPrompt(),
                req.workingDirectory(), req.typeContracts());
    }

    @PostMapping("/agents/{id}/clone")
    public Agent cloneAgent(@PathVariable String id, @RequestBody(required = false) CloneAgentRequest req) {
        return agentService.clone(id, req == null ? null : req.name());
    }

    @PostMapping("/agents/{id}/online")
    public void agentOnline(@PathVariable String id) {
        agentService.goOnline(id);
    }

    @PostMapping("/agents/{id}/offline")
    public void agentOffline(@PathVariable String id) {
        agentService.goOffline(id);
    }

    @PostMapping("/agents/{id}/heartbeat")
    public void agentHeartbeat(@PathVariable String id) {
        agentService.heartbeat(id);
    }

    @GetMapping("/cli/protocols")
    public Map<String, CliProtocolProperties.CliProtocol> cliProtocols() {
        return cliProtocolProperties.protocols();
    }

    @PostMapping("/agents/{id}/cli/send")
    public CliAgentGateway.Invocation cliSend(@PathVariable String id, @RequestBody CliSendRequest req) {
        return cliAgentGateway.send(agentService.find(id), req.message());
    }

    @GetMapping("/agents/{id}/cli/status")
    public CliAgentGateway.CliStatus cliStatus(@PathVariable String id, @RequestParam String conversationId) {
        return cliAgentGateway.status(agentService.find(id), conversationId);
    }

    @GetMapping("/agents/{id}/cli/result")
    public Map<String, String> cliResult(@PathVariable String id, @RequestParam String conversationId) {
        String result = cliAgentGateway.result(agentService.find(id), conversationId);
        return Map.of("result", result == null ? "" : result);
    }

    @GetMapping("/agents/{id}/cli/messages")
    public List<CliAgentGateway.CliMessage> cliMessages(@PathVariable String id, @RequestParam String conversationId) {
        return cliAgentGateway.messages(agentService.find(id), conversationId);
    }

    @PostMapping("/subscriptions")
    public com.board.domain.entity.ChannelSubscription subscribe(@RequestBody SubscribeRequest req) {
        return subscriptionService.subscribe(req.channelType(), req.agentId(), req.taskTypes());
    }

    @DeleteMapping("/subscriptions/{id}")
    public void unsubscribe(@PathVariable String id) {
        subscriptionService.unsubscribe(id);
    }

    @GetMapping("/subscriptions")
    public List<com.board.domain.entity.ChannelSubscription> subscriptions() {
        return subscriptionRepository.findAll();
    }

    @PostMapping("/channels/{channelType}/inbound")
    public com.board.domain.entity.ChannelMessage inbound(@PathVariable String channelType,
                                                          @RequestBody InboundRequest req) {
        return channelService.receive(channelType,
                new ChannelAdapter.InboundMessage(req.externalId(), req.sender(), req.content(), req.signature()));
    }

    @GetMapping("/capability-tags")
    public List<String> capabilityTags() {
        return capabilityTagService.list();
    }

    @PostMapping("/capability-tags")
    public Map<String, String> addCapabilityTag(@RequestBody CapabilityTagRequest req) {
        return Map.of("name", capabilityTagService.add(req.name()));
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "UP");
    }
}
