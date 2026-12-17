package com.board;

import com.board.domain.DomainException;
import com.board.domain.entity.Agent;
import com.board.domain.entity.Task;
import com.board.domain.enums.AgentStatus;
import com.board.domain.enums.TaskStatus;
import com.board.domain.repository.AgentRepository;
import com.board.domain.repository.AuditLogRepository;
import com.board.domain.repository.TaskRepository;
import com.board.domain.service.ClaimService;
import com.board.domain.service.ContractResolver;
import com.board.domain.service.ResultService;
import com.board.domain.service.TaskSessionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;

import java.time.Clock;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
class TaskSessionAndContractTest {

    private static final String SCHEMA = """
        {"type":"object","required":["summary"],"properties":{"summary":{"type":"string"}}}
        """;

    @Autowired
    TaskSessionService sessionService;
    @Autowired
    ClaimService claimService;
    @Autowired
    ResultService resultService;
    @Autowired
    ContractResolver contractResolver;
    @Autowired
    com.board.domain.service.AgentService agentService;
    @Autowired
    com.board.domain.service.LineageService lineageService;
    @Autowired
    TaskRepository taskRepository;
    @Autowired
    AgentRepository agentRepository;
    @Autowired
    AuditLogRepository auditLogRepository;
    @Autowired
    TestData data;
    @Autowired
    DatabaseCleaner cleaner;

    @MockBean
    Clock clock;

    @BeforeEach
    void setUp() {
        cleaner.clean();
        when(clock.instant()).thenReturn(Instant.parse("2026-01-01T00:00:00Z"));
    }

    private Agent agentWithoutContract(String id) {
        Agent agent = new Agent(id, "name-" + id, "CATDESK", "desc", "[]", null,
                AgentStatus.ONLINE, Instant.parse("2026-01-01T00:00:00Z"));
        return agentRepository.save(agent);
    }

    private String claimAndRun(String taskId, String agentId) {
        String token = claimService.claim(taskId, agentId);
        claimService.start(taskId, agentId, token);
        return token;
    }

    @Test
    void bindsSessionToTaskAndRecordsAudit() {
        data.agent("a1", AgentStatus.ONLINE);
        data.task("t1", null, SCHEMA);
        String token = claimAndRun("t1", "a1");

        Task task = sessionService.bind("t1", "a1", token, "sess-1", "conv-1");

        assertEquals("sess-1", task.getSessionId());
        assertEquals("conv-1", task.getConversationId());
        Task reloaded = taskRepository.findById("t1").orElseThrow();
        assertEquals("conv-1", reloaded.getConversationId());
        assertTrue(auditLogRepository.findByTaskIdOrderByCreatedAtAsc("t1").stream()
                .anyMatch(log -> "SESSION_BOUND".equals(log.getAction())));
    }

    @Test
    void rejectsSessionBindingWithWrongLease() {
        data.agent("a1", AgentStatus.ONLINE);
        data.task("t1", null, SCHEMA);
        claimAndRun("t1", "a1");

        DomainException ex = assertThrows(DomainException.class,
                () -> sessionService.bind("t1", "a1", "wrong", "sess", "conv"));
        assertEquals("INVALID_LEASE", ex.getCode());
        assertNull(taskRepository.findById("t1").orElseThrow().getConversationId());
    }

    @Test
    void rejectsSessionBindingWithoutConversationId() {
        data.agent("a1", AgentStatus.ONLINE);
        data.task("t1", null, SCHEMA);
        String token = claimAndRun("t1", "a1");

        DomainException ex = assertThrows(DomainException.class,
                () -> sessionService.bind("t1", "a1", token, "sess", "  "));
        assertEquals("SESSION_ID_REQUIRED", ex.getCode());
    }

    @Test
    void pendingTaskHasNoLeaseToBindSession() {
        data.agent("a1", AgentStatus.ONLINE);
        data.task("t1", null, SCHEMA);

        DomainException ex = assertThrows(DomainException.class,
                () -> sessionService.bind("t1", "a1", "any", "sess", "conv"));
        assertEquals("INVALID_LEASE", ex.getCode());
    }

    @Test
    void taskSchemaWinsOverAgentContract() {
        data.agent("a1", AgentStatus.ONLINE);
        data.task("t1", null, SCHEMA);

        ContractResolver.Resolved resolved = contractResolver.resolve(taskRepository.findById("t1").orElseThrow());

        assertEquals(ContractResolver.SOURCE_TASK, resolved.source());
        assertEquals(SCHEMA, resolved.schema());
    }

    @Test
    void fallsBackToAgentContractWhenTaskHasNone() {
        Agent agent = data.agent("a1", AgentStatus.ONLINE);
        agent.updateProfile("desc", "[]", SCHEMA);
        agentRepository.save(agent);
        data.task("t1");
        String token = claimAndRun("t1", "a1");

        ContractResolver.Resolved resolved = contractResolver.resolve(taskRepository.findById("t1").orElseThrow());
        assertEquals(ContractResolver.SOURCE_AGENT, resolved.source());

        var rejected = resultService.submit("t1", "a1", token, "{\"other\":1}");
        assertFalse(rejected.isSchemaValid());
        assertEquals(TaskStatus.FAILED, taskRepository.findById("t1").orElseThrow().getStatus());
    }

    @Test
    void acceptsResultWhenNoContractConfiguredAnywhere() {
        agentWithoutContract("a1");
        data.task("t1");
        String token = claimAndRun("t1", "a1");

        assertEquals(ContractResolver.SOURCE_NONE,
                contractResolver.resolve(taskRepository.findById("t1").orElseThrow()).source());

        var result = resultService.submit("t1", "a1", token, "{\"anything\":true}");

        assertTrue(result.isSchemaValid());
        assertEquals(TaskStatus.DONE, taskRepository.findById("t1").orElseThrow().getStatus());
    }

    @Test
    void rejectsNonJsonPayloadEvenWithoutContract() {
        agentWithoutContract("a1");
        data.task("t1");
        String token = claimAndRun("t1", "a1");

        var result = resultService.submit("t1", "a1", token, "not json at all");

        assertFalse(result.isSchemaValid());
        assertEquals(TaskStatus.FAILED, taskRepository.findById("t1").orElseThrow().getStatus());
    }

    @Test
    void agentTypeContractWinsOverAgentDefault() {
        Agent agent = data.agent("a1", AgentStatus.ONLINE);
        agent.updateProfile("desc", "[]", SCHEMA,
                "{\"coding\":{\"type\":\"object\",\"required\":[\"files\"],"
                        + "\"properties\":{\"files\":{\"type\":\"array\"}}}}");
        agentRepository.save(agent);
        data.task("t1", null, null, "CODING");
        String token = claimAndRun("t1", "a1");

        ContractResolver.Resolved resolved = contractResolver.resolve(taskRepository.findById("t1").orElseThrow());
        assertEquals(ContractResolver.SOURCE_AGENT_TYPE, resolved.source());

        var rejected = resultService.submit("t1", "a1", token, "{\"summary\":\"no files\"}");
        assertFalse(rejected.isSchemaValid());

        String token2 = claimAndRun2("t2", "a1");
        var accepted = resultService.submit("t2", "a1", token2, "{\"files\":[\"a.txt\"]}");
        assertTrue(accepted.isSchemaValid());
    }

    private String claimAndRun2(String taskId, String agentId) {
        data.task(taskId, null, null, "CODING");
        return claimAndRun(taskId, agentId);
    }

    @Test
    void typeContractLookupIgnoresCaseAndFallsBackForOtherTypes() {
        Agent agent = data.agent("a1", AgentStatus.ONLINE);
        agent.updateProfile("desc", "[]", SCHEMA, "{\"Coding\":{\"type\":\"object\"}}");
        agentRepository.save(agent);

        data.task("t1", null, null, "coding");
        claimAndRun("t1", "a1");
        assertEquals(ContractResolver.SOURCE_AGENT_TYPE,
                contractResolver.resolve(taskRepository.findById("t1").orElseThrow()).source());

        data.task("t2", null, null, "REVIEW");
        claimAndRun("t2", "a1");
        assertEquals(ContractResolver.SOURCE_AGENT,
                contractResolver.resolve(taskRepository.findById("t2").orElseThrow()).source());
    }

    @Test
    void taskSchemaStillWinsOverAgentTypeContract() {
        Agent agent = data.agent("a1", AgentStatus.ONLINE);
        agent.updateProfile("desc", "[]", SCHEMA, "{\"GENERIC\":{\"type\":\"object\"}}");
        agentRepository.save(agent);
        data.task("t1", null, SCHEMA, "GENERIC");
        claimAndRun("t1", "a1");

        assertEquals(ContractResolver.SOURCE_TASK,
                contractResolver.resolve(taskRepository.findById("t1").orElseThrow()).source());
    }

    @Test
    void rejectsMalformedTypeContracts() {
        data.agent("a1", AgentStatus.ONLINE);

        DomainException notObject = assertThrows(DomainException.class,
                () -> agentService.update("a1", null, null, null, null, null, null, null, "[]"));
        assertEquals("AGENT_CONTRACT_INVALID", notObject.getCode());

        DomainException notSchema = assertThrows(DomainException.class,
                () -> agentService.update("a1", null, null, null, null, null, null, null,
                        "{\"CODING\":123}"));
        assertEquals("AGENT_CONTRACT_INVALID", notSchema.getCode());
    }

    @Test
    void normalizesTypeContractKeysAndAcceptsObjectSchemas() {
        data.agent("a1", AgentStatus.ONLINE);

        agentService.update("a1", null, null, null, null, null, null, null,
                "{\" Coding \":{\"type\":\"object\"}}");

        Agent reloaded = agentRepository.findById("a1").orElseThrow();
        assertEquals("{\"CODING\":\"{\\\"type\\\":\\\"object\\\"}\"}", reloaded.getTypeContracts());
    }

    @Test
    void lineageSummariesKeepChainOrder() {        data.task("a");
        data.task("b", "a");
        data.task("c", "b");

        var summaries = lineageService.summaries(lineageService.ancestors("c"));

        assertEquals(java.util.List.of("b", "a"), summaries.stream().map(s -> s.id()).toList());
        assertEquals("title-a", summaries.get(1).title());
        assertEquals(TaskStatus.PENDING, summaries.get(0).status());
    }
}
