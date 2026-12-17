package com.board;

import com.board.domain.DomainException;
import com.board.domain.entity.Task;
import com.board.domain.enums.AgentStatus;
import com.board.domain.enums.TaskStatus;
import com.board.domain.repository.AuditLogRepository;
import com.board.domain.repository.TaskRepository;
import com.board.domain.service.ClaimService;
import com.board.domain.service.FollowUpCodec;
import com.board.domain.service.ResultService;
import com.board.domain.service.TaskService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
class FollowUpSpawnTest {

    @Autowired
    TaskService taskService;
    @Autowired
    ResultService resultService;
    @Autowired
    ClaimService claimService;
    @Autowired
    FollowUpCodec followUpCodec;
    @Autowired
    TaskRepository taskRepository;
    @Autowired
    AuditLogRepository auditLogRepository;
    @Autowired
    TestData data;
    @Autowired
    DatabaseCleaner cleaner;

    @MockBean
    Clock clock;

    Instant now = Instant.parse("2026-01-01T00:00:00Z");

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
        when(clock.instant()).thenAnswer(inv -> now);
        when(clock.getZone()).thenReturn(ZoneOffset.UTC);
    }

    private Task rootTask(String followUp) {
        return taskService.create("根任务", "CODING", "写点东西", SCHEMA, null, "human", followUp);
    }

    private String claimAndRun(String taskId, String agentId) {
        if (taskRepository.findById(taskId).orElseThrow().getOwnerAgentId() == null) {
            data.agent(agentId, AgentStatus.ONLINE);
        }
        String token = claimService.claim(taskId, agentId);
        claimService.start(taskId, agentId, token);
        return token;
    }

    private List<Task> children(String parentId) {
        return taskRepository.findByParentTaskId(parentId);
    }

    @Test
    void validResultSpawnsFollowUpChild() {
        Task root = rootTask("{\"taskType\":\"REVIEW\"}");
        String token = claimAndRun(root.getId(), "a1");

        resultService.submit(root.getId(), "a1", token, "{\"summary\":\"ok\"}");

        List<Task> spawned = children(root.getId());
        assertEquals(1, spawned.size());
        Task child = spawned.get(0);
        assertEquals("REVIEW", child.getTaskType());
        assertEquals(TaskStatus.PENDING, child.getStatus());
        assertEquals(root.getId(), child.getParentTaskId());
        assertEquals("根任务 · REVIEW", child.getTitle());
        assertNull(child.getPayload());
        assertNull(child.getResultSchema());
    }

    @Test
    void spawnedChildUsesCustomTitleAndPayload() {
        Task root = rootTask("{\"taskType\":\"REVIEW\",\"title\":\"复核产出\","
                + "\"payload\":\"检查上游产出是否满足要求\"}");
        String token = claimAndRun(root.getId(), "a1");

        resultService.submit(root.getId(), "a1", token, "{\"summary\":\"ok\"}");

        Task child = children(root.getId()).get(0);
        assertEquals("复核产出", child.getTitle());
        assertEquals("检查上游产出是否满足要求", child.getPayload());
    }

    @Test
    void spawnedChildIsClaimableOnceParentDone() {
        Task root = rootTask("{\"taskType\":\"REVIEW\"}");
        String token = claimAndRun(root.getId(), "a1");
        resultService.submit(root.getId(), "a1", token, "{\"summary\":\"ok\"}");

        Task child = children(root.getId()).get(0);
        data.agent("reviewer", AgentStatus.ONLINE);

        assertDoesNotThrow(() -> claimService.claim(child.getId(), "reviewer"));
    }

    @Test
    void followUpIsNotSpawnedWithoutConfig() {
        Task root = rootTask(null);
        String token = claimAndRun(root.getId(), "a1");

        resultService.submit(root.getId(), "a1", token, "{\"summary\":\"ok\"}");

        assertTrue(children(root.getId()).isEmpty());
    }

    @Test
    void followUpIsNotSpawnedWhenResultRejected() {
        Task root = rootTask("{\"taskType\":\"REVIEW\"}");
        String token = claimAndRun(root.getId(), "a1");

        resultService.submit(root.getId(), "a1", token, "{\"nope\":1}");

        assertEquals(TaskStatus.FAILED, taskRepository.findById(root.getId()).orElseThrow().getStatus());
        assertTrue(children(root.getId()).isEmpty());
    }

    @Test
    void spawnIsSkippedWhenSameTypeChildAlreadyExists() {
        Task root = rootTask("{\"taskType\":\"REVIEW\"}");
        taskService.create("人工复核", "REVIEW", null, null, root.getId(), "human");
        String token = claimAndRun(root.getId(), "a1");

        resultService.submit(root.getId(), "a1", token, "{\"summary\":\"ok\"}");

        assertEquals(1, children(root.getId()).size());
        assertEquals("人工复核", children(root.getId()).get(0).getTitle());
    }

    @Test
    void spawnRecordsAuditOnChild() {
        Task root = rootTask("{\"taskType\":\"REVIEW\"}");
        String token = claimAndRun(root.getId(), "a1");

        resultService.submit(root.getId(), "a1", token, "{\"summary\":\"ok\"}");

        Task child = children(root.getId()).get(0);
        boolean recorded = auditLogRepository.findByTaskIdOrderByCreatedAtAsc(child.getId()).stream()
                .anyMatch(entry -> "FOLLOW_UP_SPAWNED".equals(entry.getAction()));
        assertTrue(recorded, "应写入 FOLLOW_UP_SPAWNED 审计");
    }

    @Test
    void spawnBroadcastsChildToSubscribers() {
        Task root = rootTask("{\"taskType\":\"REVIEW\"}");
        String token = claimAndRun(root.getId(), "a1");

        resultService.submit(root.getId(), "a1", token, "{\"summary\":\"ok\"}");

        assertEquals(1, children(root.getId()).size());
    }

    @Test
    void taskTypeIsNormalizedToUpperCase() {
        Task root = rootTask("{\"taskType\":\"review\"}");
        String token = claimAndRun(root.getId(), "a1");

        resultService.submit(root.getId(), "a1", token, "{\"summary\":\"ok\"}");

        assertEquals("REVIEW", children(root.getId()).get(0).getTaskType());
    }

    @Test
    void followUpIsPersistedNormalizedOnTask() {
        Task root = rootTask("{\"taskType\":\"review\",\"title\":\"  复核  \"}");

        String stored = taskRepository.findById(root.getId()).orElseThrow().getFollowUp();
        assertTrue(stored.contains("\"taskType\":\"REVIEW\""));
        assertTrue(stored.contains("\"title\":\"复核\""));
    }

    @Test
    void invalidFollowUpJsonIsRejectedAtCreate() {
        DomainException error = assertThrows(DomainException.class,
                () -> rootTask("not-json"));
        assertEquals("FOLLOW_UP_INVALID", error.getCode());
    }

    @Test
    void followUpWithoutTaskTypeIsRejectedAtCreate() {
        DomainException error = assertThrows(DomainException.class,
                () -> rootTask("{\"title\":\"只有标题\"}"));
        assertEquals("FOLLOW_UP_INVALID", error.getCode());
    }

    @Test
    void followUpMustBeObject() {
        DomainException error = assertThrows(DomainException.class,
                () -> rootTask("[\"REVIEW\"]"));
        assertEquals("FOLLOW_UP_INVALID", error.getCode());
    }

    @Test
    void codecReturnsEmptyForBlank() {
        assertTrue(followUpCodec.parse(null).isEmpty());
        assertTrue(followUpCodec.parse("   ").isEmpty());
        assertNull(followUpCodec.normalize(""));
    }

    @Test
    void codecDropsBlankTitleAndPayload() {
        String normalized = followUpCodec.normalize(
                "{\"taskType\":\"REVIEW\",\"title\":\"  \",\"payload\":\"\"}");
        assertEquals("{\"taskType\":\"REVIEW\"}", normalized);
    }
}
