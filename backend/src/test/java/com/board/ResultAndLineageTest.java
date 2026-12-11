package com.board;

import com.board.domain.DomainException;
import com.board.domain.entity.Task;
import com.board.domain.enums.AgentStatus;
import com.board.domain.enums.TaskStatus;
import com.board.domain.repository.TaskRepository;
import com.board.domain.repository.TaskResultRepository;
import com.board.domain.service.ClaimService;
import com.board.domain.service.LineageService;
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
class ResultAndLineageTest {

    @Autowired
    ResultService resultService;
    @Autowired
    ClaimService claimService;
    @Autowired
    LineageService lineageService;
    @Autowired
    TaskService taskService;
    @Autowired
    TaskRepository taskRepository;
    @Autowired
    TaskResultRepository resultRepository;
    @Autowired
    TestData data;
    @Autowired
    DatabaseCleaner cleaner;

    @MockBean
    Clock clock;

    Instant now = Instant.parse("2026-01-01T00:00:00Z");

    static final String SCHEMA = """
        {
          "$schema": "https://json-schema.org/draft/2020-12/schema",
          "type": "object",
          "properties": {
            "summary": { "type": "string" },
            "score": { "type": "integer", "minimum": 0 }
          },
          "required": ["summary", "score"],
          "additionalProperties": false
        }
        """;

    @BeforeEach
    void setUp() {
        cleaner.clean();
        when(clock.instant()).thenAnswer(inv -> now);
        when(clock.getZone()).thenReturn(ZoneOffset.UTC);
    }

    private String claimAndRun(String taskId, String agentId) {
        data.agent(agentId, AgentStatus.ONLINE);
        String token = claimService.claim(taskId, agentId);
        claimService.start(taskId, agentId, token);
        return token;
    }

    @Test
    void validResultAcceptedAndTaskDone() {
        data.task("t1", null, SCHEMA);
        String token = claimAndRun("t1", "a1");

        var result = resultService.submit("t1", "a1", token, "{\"summary\":\"ok\",\"score\":9}");

        assertTrue(result.isSchemaValid());
        assertEquals(TaskStatus.DONE, taskRepository.findById("t1").orElseThrow().getStatus());
        assertEquals(1, resultRepository.findByTaskId("t1").size());
    }

    @Test
    void invalidResultRejectedAndTaskFailed() {
        data.task("t1", null, SCHEMA);
        String token = claimAndRun("t1", "a1");

        var result = resultService.submit("t1", "a1", token, "{\"summary\":\"ok\"}");

        assertFalse(result.isSchemaValid());
        assertEquals(TaskStatus.FAILED, taskRepository.findById("t1").orElseThrow().getStatus());
    }

    @Test
    void invalidResultBlocksDownstreamToPreventCascade() {
        data.task("parent", null, SCHEMA);
        data.task("child", "parent", SCHEMA);
        data.task("grandchild", "child", SCHEMA);
        String token = claimAndRun("parent", "a1");

        resultService.submit("parent", "a1", token, "{\"summary\":\"bad\"}");

        assertEquals(TaskStatus.TERMINATED, taskRepository.findById("child").orElseThrow().getStatus());
        assertEquals(TaskStatus.TERMINATED, taskRepository.findById("grandchild").orElseThrow().getStatus());
    }

    @Test
    void validResultLeavesDownstreamClaimableAfterDependencyReady() {
        data.task("parent", null, SCHEMA);
        data.task("child", "parent", SCHEMA);
        String token = claimAndRun("parent", "a1");

        resultService.submit("parent", "a1", token, "{\"summary\":\"ok\",\"score\":5}");

        data.agent("a2", AgentStatus.ONLINE);
        assertDoesNotThrow(() -> claimService.claim("child", "a2"));
    }

    @Test
    void resultRejectedWithWrongLease() {
        data.task("t1", null, SCHEMA);
        claimAndRun("t1", "a1");

        DomainException ex = assertThrows(DomainException.class,
                () -> resultService.submit("t1", "a1", "wrong", "{}"));
        assertEquals("INVALID_LEASE", ex.getCode());
    }

    @Test
    void selfCycleRejected() {
        data.task("t1");
        DomainException ex = assertThrows(DomainException.class,
                () -> lineageService.assertNoCycle("t1", "t1"));
        assertEquals("CYCLE_DETECTED", ex.getCode());
    }

    @Test
    void ancestorChainDetected() {
        data.task("a");
        data.task("b", "a");
        data.task("c", "b");

        assertEquals(List.of("b", "a"), lineageService.ancestors("c"));
    }

    @Test
    void descendantChainDetected() {
        data.task("a");
        data.task("b", "a");
        data.task("c", "b");

        List<String> descendants = lineageService.descendants("a");
        assertTrue(descendants.contains("b"));
        assertTrue(descendants.contains("c"));
    }

    @Test
    void indirectCycleRejectedAtReparent() {
        data.task("a");
        data.task("b", "a");
        data.task("c", "b");

        DomainException ex = assertThrows(DomainException.class,
                () -> taskService.reparent("a", "c", "human"));
        assertEquals("CYCLE_DETECTED", ex.getCode());
    }
}
