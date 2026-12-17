package com.board;

import com.board.domain.DomainException;
import com.board.domain.entity.Task;
import com.board.domain.enums.AgentStatus;
import com.board.domain.enums.TaskStatus;
import com.board.domain.repository.AuditLogRepository;
import com.board.domain.repository.TaskRepository;
import com.board.domain.service.AgentFollowUpService;
import com.board.domain.service.CapabilityTagService;
import com.board.domain.service.ClaimService;
import com.board.domain.service.ResultService;
import com.board.domain.service.TaskService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AgentFollowUpTest {

    @Autowired
    AgentFollowUpService agentFollowUpService;
    @Autowired
    TaskService taskService;
    @Autowired
    ClaimService claimService;
    @Autowired
    ResultService resultService;
    @Autowired
    CapabilityTagService capabilityTagService;
    @Autowired
    TaskRepository taskRepository;
    @Autowired
    AuditLogRepository auditLogRepository;
    @Autowired
    TestData data;
    @Autowired
    DatabaseCleaner cleaner;
    @Autowired
    MockMvc mvc;

    static final String SCHEMA = """
        {
          "type": "object",
          "properties": { "summary": { "type": "string" } },
          "required": ["summary"]
        }
        """;

    @BeforeEach
    void setUp() {
        cleaner.clean();
    }

    private Task runningTask(String agentId) {
        Task root = taskService.create("根任务", "CODING", "写点东西", SCHEMA, null, "human");
        data.agent(agentId, AgentStatus.ONLINE);
        String token = claimService.claim(root.getId(), agentId);
        claimService.start(root.getId(), agentId, token);
        return taskRepository.findById(root.getId()).orElseThrow();
    }

    private String tokenOf(Task task) {
        return taskRepository.findById(task.getId()).orElseThrow().getClaimToken();
    }

    private List<Task> children(String parentId) {
        return taskRepository.findByParentTaskId(parentId);
    }

    @Test
    void agentCreatesFollowUpChild() {
        Task root = runningTask("a1");

        AgentFollowUpService.Created created = agentFollowUpService.create(root.getId(), "a1",
                tokenOf(root), "复核产出", "REVIEW", "检查上游产出是否满足要求");

        assertTrue(created.created());
        Task child = created.task();
        assertEquals("复核产出", child.getTitle());
        assertEquals("REVIEW", child.getTaskType());
        assertEquals("检查上游产出是否满足要求", child.getPayload());
        assertEquals(root.getId(), child.getParentTaskId());
        assertEquals(TaskStatus.PENDING, child.getStatus());
        assertNull(child.getResultSchema());
    }

    @Test
    void titleDefaultsToParentTitleAndType() {
        Task root = runningTask("a1");

        Task child = agentFollowUpService.create(root.getId(), "a1", tokenOf(root), "  ", "REVIEW", null).task();

        assertEquals("根任务 · REVIEW", child.getTitle());
        assertNull(child.getPayload());
    }

    @Test
    void taskTypeIsNormalizedToUpperCase() {
        Task root = runningTask("a1");

        Task child = agentFollowUpService.create(root.getId(), "a1", tokenOf(root), null, " review ", null).task();

        assertEquals("REVIEW", child.getTaskType());
    }

    @Test
    void longTitleIsTruncated() {
        Task root = runningTask("a1");

        Task child = agentFollowUpService.create(root.getId(), "a1", tokenOf(root),
                "标".repeat(400), "REVIEW", null).task();

        assertEquals(256, child.getTitle().length());
    }

    @Test
    void rejectsInvalidToken() {
        Task root = runningTask("a1");

        DomainException error = assertThrows(DomainException.class,
                () -> agentFollowUpService.create(root.getId(), "a1", "wrong-token", "复核", "REVIEW", null));

        assertEquals("INVALID_LEASE", error.getCode());
        assertTrue(children(root.getId()).isEmpty());
    }

    @Test
    void rejectsOtherAgent() {
        Task root = runningTask("a1");
        data.agent("a2", AgentStatus.ONLINE);

        DomainException error = assertThrows(DomainException.class,
                () -> agentFollowUpService.create(root.getId(), "a2", tokenOf(root), "复核", "REVIEW", null));

        assertEquals("INVALID_LEASE", error.getCode());
        assertTrue(children(root.getId()).isEmpty());
    }

    @Test
    void rejectsWhenTaskNotClaimed() {
        Task root = taskService.create("根任务", "CODING", "写点东西", SCHEMA, null, "human");

        DomainException error = assertThrows(DomainException.class,
                () -> agentFollowUpService.create(root.getId(), "a1", "any", "复核", "REVIEW", null));

        assertEquals("TASK_NOT_ACTIVE", error.getCode());
    }

    @Test
    void rejectsAfterTaskIsDone() {
        Task root = runningTask("a1");
        String token = tokenOf(root);
        resultService.submit(root.getId(), "a1", token, "{\"summary\":\"ok\"}");

        DomainException error = assertThrows(DomainException.class,
                () -> agentFollowUpService.create(root.getId(), "a1", token, "复核", "REVIEW", null));

        assertEquals("TASK_NOT_ACTIVE", error.getCode());
    }

    @Test
    void rejectsUnknownTask() {
        DomainException error = assertThrows(DomainException.class,
                () -> agentFollowUpService.create("nope", "a1", "any", "复核", "REVIEW", null));

        assertEquals("TASK_NOT_FOUND", error.getCode());
    }

    @Test
    void rejectsBlankTaskType() {
        Task root = runningTask("a1");

        DomainException error = assertThrows(DomainException.class,
                () -> agentFollowUpService.create(root.getId(), "a1", tokenOf(root), "复核", "  ", null));

        assertEquals("TASK_TYPE_REQUIRED", error.getCode());
    }

    @Test
    void rejectsTaskTypeMissingFromCapabilityLibrary() {
        capabilityTagService.add("REVIEW");
        Task root = runningTask("a1");

        DomainException error = assertThrows(DomainException.class,
                () -> agentFollowUpService.create(root.getId(), "a1", tokenOf(root), "复核", "DEPLOY", null));

        assertEquals("TASK_TYPE_UNKNOWN", error.getCode());
        assertTrue(error.getMessage().contains("REVIEW"));
        assertTrue(children(root.getId()).isEmpty());
    }

    @Test
    void acceptsKnownTaskTypeFromCapabilityLibrary() {
        capabilityTagService.add("review");
        Task root = runningTask("a1");

        Task child = agentFollowUpService.create(root.getId(), "a1", tokenOf(root), "复核", "review", null).task();

        assertEquals("REVIEW", child.getTaskType());
    }

    @Test
    void acceptsAnyTaskTypeWhenLibraryIsEmpty() {
        Task root = runningTask("a1");

        Task child = agentFollowUpService.create(root.getId(), "a1", tokenOf(root), "部署", "DEPLOY", null).task();

        assertEquals("DEPLOY", child.getTaskType());
    }

    @Test
    void duplicateRequestReturnsExistingChild() {
        Task root = runningTask("a1");
        String token = tokenOf(root);
        Task first = agentFollowUpService.create(root.getId(), "a1", token, "复核产出", "REVIEW", "说明").task();

        AgentFollowUpService.Created second = agentFollowUpService.create(root.getId(), "a1", token,
                "复核产出", "review", "说明");

        assertFalse(second.created());
        assertEquals(first.getId(), second.task().getId());
        assertEquals(1, children(root.getId()).size());
    }

    @Test
    void differentTitleCreatesAnotherChild() {
        Task root = runningTask("a1");
        String token = tokenOf(root);
        agentFollowUpService.create(root.getId(), "a1", token, "复核产出", "REVIEW", null);

        AgentFollowUpService.Created second = agentFollowUpService.create(root.getId(), "a1", token,
                "补充测试", "TESTING", null);

        assertTrue(second.created());
        assertEquals(2, children(root.getId()).size());
    }

    @Test
    void writesAgentFollowUpAudit() {
        Task root = runningTask("a1");

        Task child = agentFollowUpService.create(root.getId(), "a1", tokenOf(root), "复核", "REVIEW", null).task();

        boolean recorded = auditLogRepository.findByTaskIdOrderByCreatedAtAsc(child.getId()).stream()
                .anyMatch(entry -> "AGENT_FOLLOW_UP_CREATED".equals(entry.getAction())
                        && "a1".equals(entry.getActor()));
        assertTrue(recorded, "应写入 AGENT_FOLLOW_UP_CREATED 审计");
    }

    @Test
    void childIsGatedUntilParentResultIsValid() {
        Task root = runningTask("a1");
        String token = tokenOf(root);
        Task child = agentFollowUpService.create(root.getId(), "a1", token, "复核", "REVIEW", null).task();
        data.agent("reviewer", AgentStatus.ONLINE);

        DomainException error = assertThrows(DomainException.class,
                () -> claimService.claim(child.getId(), "reviewer"));
        assertEquals("DEPENDENCY_NOT_READY", error.getCode());

        resultService.submit(root.getId(), "a1", token, "{\"summary\":\"ok\"}");

        assertDoesNotThrow(() -> claimService.claim(child.getId(), "reviewer"));
    }

    @Test
    void manualFollowUpIsSkippedWhenAgentAlreadyCreatedSameType() {
        Task root = taskService.create("根任务", "CODING", "写点东西", SCHEMA, null, "human",
                "{\"taskType\":\"REVIEW\"}");
        data.agent("a1", AgentStatus.ONLINE);
        String token = claimService.claim(root.getId(), "a1");
        claimService.start(root.getId(), "a1", token);
        agentFollowUpService.create(root.getId(), "a1", token, "Agent 自建复核", "REVIEW", null);

        resultService.submit(root.getId(), "a1", token, "{\"summary\":\"ok\"}");

        List<Task> spawned = children(root.getId());
        assertEquals(1, spawned.size());
        assertEquals("Agent 自建复核", spawned.get(0).getTitle());
    }

    @Test
    void apiCreatesFollowUpAndReturns201() throws Exception {
        Task root = runningTask("a1");

        mvc.perform(post("/api/tasks/" + root.getId() + "/follow-ups")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"agentId\":\"a1\",\"token\":\"" + tokenOf(root)
                                + "\",\"title\":\"复核产出\",\"taskType\":\"review\",\"payload\":\"检查产出\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("复核产出"))
                .andExpect(jsonPath("$.taskType").value("REVIEW"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.parentTaskId").value(root.getId()))
                .andExpect(jsonPath("$.created").value(true));
    }

    @Test
    void apiReturns200ForDuplicate() throws Exception {
        Task root = runningTask("a1");
        String body = "{\"agentId\":\"a1\",\"token\":\"" + tokenOf(root)
                + "\",\"title\":\"复核产出\",\"taskType\":\"REVIEW\"}";
        mvc.perform(post("/api/tasks/" + root.getId() + "/follow-ups")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());

        mvc.perform(post("/api/tasks/" + root.getId() + "/follow-ups")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(false));
    }

    @Test
    void apiRejectsInvalidLease() throws Exception {
        Task root = runningTask("a1");

        mvc.perform(post("/api/tasks/" + root.getId() + "/follow-ups")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"agentId\":\"a1\",\"token\":\"bad\",\"title\":\"复核\",\"taskType\":\"REVIEW\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_LEASE"));
    }
}
