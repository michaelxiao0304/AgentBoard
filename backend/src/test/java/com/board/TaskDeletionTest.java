package com.board;

import com.board.domain.DomainException;
import com.board.domain.enums.AgentStatus;
import com.board.domain.enums.TaskStatus;
import com.board.domain.repository.AuditLogRepository;
import com.board.domain.repository.TaskRepository;
import com.board.domain.repository.TaskResultRepository;
import com.board.domain.service.ClaimService;
import com.board.domain.service.InterventionService;
import com.board.domain.service.ResultService;
import com.board.domain.service.TaskDeletionService;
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
class TaskDeletionTest {

    private static final String SCHEMA = """
        {"type":"object","required":["summary"],"properties":{"summary":{"type":"string"}}}
        """;

    @Autowired
    TaskDeletionService deletionService;
    @Autowired
    ClaimService claimService;
    @Autowired
    ResultService resultService;
    @Autowired
    InterventionService interventionService;
    @Autowired
    TaskRepository taskRepository;
    @Autowired
    TaskResultRepository resultRepository;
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

    @Test
    void deletesPendingTask() {
        data.task("t1");

        assertEquals(1, deletionService.delete("t1", "human"));
        assertFalse(taskRepository.existsById("t1"));
    }

    @Test
    void deletesTerminatedTask() {
        data.agent("a1", AgentStatus.ONLINE);
        data.task("t1");
        String token = claimService.claim("t1", "a1");
        claimService.start("t1", "a1", token);
        interventionService.terminate("t1", "stop", "human");
        assertEquals(TaskStatus.TERMINATED, taskRepository.findById("t1").orElseThrow().getStatus());

        deletionService.delete("t1", "human");
        assertFalse(taskRepository.existsById("t1"));
    }

    @Test
    void deletesDoneTaskWithResults() {
        data.agent("a1", AgentStatus.ONLINE);
        data.task("t1", null, SCHEMA);
        String token = claimService.claim("t1", "a1");
        claimService.start("t1", "a1", token);
        resultService.submit("t1", "a1", token, "{\"summary\":\"ok\"}");
        assertEquals(1, resultRepository.findByTaskId("t1").size());

        deletionService.delete("t1", "human");
        assertFalse(taskRepository.existsById("t1"));
        assertTrue(resultRepository.findByTaskId("t1").isEmpty());
    }

    @Test
    void cascadesToDescendants() {
        data.task("root");
        data.task("child", "root");
        data.task("grand", "child");

        assertEquals(3, deletionService.delete("root", "human"));
        assertFalse(taskRepository.existsById("root"));
        assertFalse(taskRepository.existsById("child"));
        assertFalse(taskRepository.existsById("grand"));
    }

    @Test
    void keepsUnrelatedBranch() {
        data.task("root");
        data.task("child", "root");
        data.task("other");

        deletionService.delete("root", "human");
        assertTrue(taskRepository.existsById("other"));
        assertFalse(taskRepository.existsById("child"));
    }

    @Test
    void rejectsRunningTask() {
        data.agent("a1", AgentStatus.ONLINE);
        data.task("t1");
        String token = claimService.claim("t1", "a1");
        claimService.start("t1", "a1", token);

        DomainException ex = assertThrows(DomainException.class,
                () -> deletionService.delete("t1", "human"));
        assertEquals("TASK_ACTIVE", ex.getCode());
        assertTrue(taskRepository.existsById("t1"));
    }

    @Test
    void rejectsWhenDescendantIsRunning() {
        data.agent("a1", AgentStatus.ONLINE);
        data.task("root", null, SCHEMA);
        data.task("child", "root");
        String rootToken = claimService.claim("root", "a1");
        claimService.start("root", "a1", rootToken);
        resultService.submit("root", "a1", rootToken, "{\"summary\":\"ok\"}");

        String childToken = claimService.claim("child", "a1");
        claimService.start("child", "a1", childToken);

        DomainException ex = assertThrows(DomainException.class,
                () -> deletionService.delete("root", "human"));
        assertEquals("TASK_ACTIVE", ex.getCode());
        assertTrue(taskRepository.existsById("root"));
        assertTrue(taskRepository.existsById("child"));
    }

    @Test
    void rejectsUnknownTask() {
        DomainException ex = assertThrows(DomainException.class,
                () -> deletionService.delete("nope", "human"));
        assertEquals("TASK_NOT_FOUND", ex.getCode());
    }

    @Test
    void leavesAuditTrail() {
        data.task("t1");
        deletionService.delete("t1", "human");

        assertTrue(auditLogRepository.findByTaskIdOrderByCreatedAtAsc("t1").stream()
                .anyMatch(log -> log.getAction().equals("TASK_DELETED")));
    }

    @Test
    void deletingClaimedTaskIsRejectedAndLeaseIntact() {
        data.agent("a1", AgentStatus.ONLINE);
        data.task("t1");
        claimService.claim("t1", "a1");

        DomainException ex = assertThrows(DomainException.class,
                () -> deletionService.delete("t1", "human"));
        assertEquals("TASK_ACTIVE", ex.getCode());
        assertEquals(TaskStatus.CLAIMED, taskRepository.findById("t1").orElseThrow().getStatus());
    }
}
