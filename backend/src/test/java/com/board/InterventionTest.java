package com.board;

import com.board.domain.DomainException;
import com.board.domain.entity.Task;
import com.board.domain.enums.AgentStatus;
import com.board.domain.enums.TaskStatus;
import com.board.domain.repository.AuditLogRepository;
import com.board.domain.repository.TaskRepository;
import com.board.domain.service.ClaimService;
import com.board.domain.service.InterventionService;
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
class InterventionTest {

    @Autowired
    InterventionService interventionService;
    @Autowired
    ClaimService claimService;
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

    @BeforeEach
    void setUp() {
        cleaner.clean();
        when(clock.instant()).thenReturn(Instant.parse("2026-01-01T00:00:00Z"));
    }

    private String runningTask(String id) {
        data.agent("a1", AgentStatus.ONLINE);
        data.task(id);
        String token = claimService.claim(id, "a1");
        claimService.start(id, "a1", token);
        return token;
    }

    @Test
    void agentAsksQuestionMovesToBlocked() {
        String token = runningTask("t1");
        interventionService.ask("t1", "a1", token, "need schema?");

        Task task = taskRepository.findById("t1").orElseThrow();
        assertEquals(TaskStatus.BLOCKED, task.getStatus());
        assertEquals("need schema?", task.getQuestion());
    }

    @Test
    void humanAnswerResumesTask() {
        String token = runningTask("t1");
        interventionService.ask("t1", "a1", token, "need schema?");
        interventionService.answer("t1", "use v2", "human");

        Task task = taskRepository.findById("t1").orElseThrow();
        assertEquals(TaskStatus.RUNNING, task.getStatus());
        assertEquals("use v2", task.getAnswer());
        assertTrue(auditLogRepository.findByTaskIdOrderByCreatedAtAsc("t1").stream()
                .anyMatch(l -> l.getAction().equals("QUESTION_ANSWERED")));
    }

    @Test
    void answerRejectedWhenNotBlocked() {
        runningTask("t1");
        DomainException ex = assertThrows(DomainException.class,
                () -> interventionService.answer("t1", "x", "human"));
        assertEquals("TASK_NOT_BLOCKED", ex.getCode());
    }

    @Test
    void terminateClearsLeaseAndLeavesAudit() {
        String token = runningTask("t1");
        interventionService.terminate("t1", "suspicious output", "human");

        Task task = taskRepository.findById("t1").orElseThrow();
        assertEquals(TaskStatus.TERMINATED, task.getStatus());
        assertNull(task.getOwnerAgentId());
        assertNull(task.getClaimToken());
        assertTrue(auditLogRepository.findByTaskIdOrderByCreatedAtAsc("t1").stream()
                .anyMatch(l -> l.getAction().equals("TASK_TERMINATED")));
    }

    @Test
    void terminateRejectedOnFinalTask() {
        String token = runningTask("t1");
        interventionService.terminate("t1", "reason", "human");
        DomainException ex = assertThrows(DomainException.class,
                () -> interventionService.terminate("t1", "again", "human"));
        assertEquals("TASK_ALREADY_FINAL", ex.getCode());
    }

    @Test
    void askRejectedWithWrongLease() {
        runningTask("t1");
        DomainException ex = assertThrows(DomainException.class,
                () -> interventionService.ask("t1", "a1", "wrong", "q"));
        assertEquals("INVALID_LEASE", ex.getCode());
    }
}
