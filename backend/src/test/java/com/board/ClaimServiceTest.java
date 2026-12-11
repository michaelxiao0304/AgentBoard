package com.board;

import com.board.domain.DomainException;
import com.board.domain.entity.Agent;
import com.board.domain.entity.Task;
import com.board.domain.enums.AgentStatus;
import com.board.domain.enums.TaskStatus;
import com.board.domain.repository.AgentRepository;
import com.board.domain.repository.TaskRepository;
import com.board.domain.service.ClaimService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
class ClaimServiceTest {

    @Autowired
    ClaimService claimService;
    @Autowired
    TaskRepository taskRepository;
    @Autowired
    AgentRepository agentRepository;
    @Autowired
    TestData data;
    @Autowired
    DatabaseCleaner cleaner;

    @MockBean
    Clock clock;

    Instant now = Instant.parse("2026-01-01T00:00:00Z");

    @BeforeEach
    void setUp() {
        cleaner.clean();
        when(clock.instant()).thenAnswer(inv -> now);
        when(clock.getZone()).thenReturn(ZoneOffset.UTC);
    }

    @Test
    void firstWriteWins_secondClaimRejected() {
        data.agent("a1", AgentStatus.ONLINE);
        data.agent("a2", AgentStatus.ONLINE);
        data.task("t1");

        String token = claimService.claim("t1", "a1");
        assertNotNull(token);

        DomainException ex = assertThrows(DomainException.class, () -> claimService.claim("t1", "a2"));
        assertEquals("TASK_NOT_CLAIMABLE", ex.getCode());
    }

    @Test
    void claimSetsLeaseAndOwner() {
        data.agent("a1", AgentStatus.ONLINE);
        data.task("t1");

        claimService.claim("t1", "a1");

        Task task = taskRepository.findById("t1").orElseThrow();
        assertEquals(TaskStatus.CLAIMED, task.getStatus());
        assertEquals("a1", task.getOwnerAgentId());
        assertNotNull(task.getClaimToken());
        assertNotNull(task.getLeaseExpiresAt());
        assertEquals(AgentStatus.BUSY, agentRepository.findById("a1").orElseThrow().getStatus());
    }

    @Test
    void claimRejectedForOfflineAgent() {
        data.agent("a1", AgentStatus.OFFLINE);
        data.task("t1");

        DomainException ex = assertThrows(DomainException.class, () -> claimService.claim("t1", "a1"));
        assertEquals("AGENT_NOT_ACTIVE", ex.getCode());
    }

    @Test
    void heartbeatRenewsLeaseWithValidToken() {
        data.agent("a1", AgentStatus.ONLINE);
        data.task("t1");
        String token = claimService.claim("t1", "a1");
        Instant firstExpiry = taskRepository.findById("t1").orElseThrow().getLeaseExpiresAt();

        now = now.plusSeconds(60);
        claimService.heartbeat("t1", "a1", token);

        Task task = taskRepository.findById("t1").orElseThrow();
        assertTrue(task.getLeaseExpiresAt().isAfter(firstExpiry));
    }

    @Test
    void heartbeatRejectedWithWrongToken() {
        data.agent("a1", AgentStatus.ONLINE);
        data.task("t1");
        claimService.claim("t1", "a1");

        DomainException ex = assertThrows(DomainException.class,
                () -> claimService.heartbeat("t1", "a1", "wrong-token"));
        assertEquals("INVALID_LEASE", ex.getCode());
    }

    @Test
    void startTransitionsToRunningOnlyWithToken() {
        data.agent("a1", AgentStatus.ONLINE);
        data.task("t1");
        String token = claimService.claim("t1", "a1");

        claimService.start("t1", "a1", token);
        assertEquals(TaskStatus.RUNNING, taskRepository.findById("t1").orElseThrow().getStatus());

        DomainException ex = assertThrows(DomainException.class,
                () -> claimService.start("t1", "a1", token));
        assertEquals("INVALID_LEASE", ex.getCode());
    }

    @Test
    void expiredLeaseRequeuesToPending() {
        data.agent("a1", AgentStatus.ONLINE);
        data.task("t1");
        claimService.claim("t1", "a1");

        now = now.plusSeconds(301);
        int requeued = claimService.sweepExpired();

        assertEquals(1, requeued);
        Task task = taskRepository.findById("t1").orElseThrow();
        assertEquals(TaskStatus.PENDING, task.getStatus());
        assertNull(task.getOwnerAgentId());
        assertNull(task.getClaimToken());
        assertNull(task.getLeaseExpiresAt());
        assertEquals(AgentStatus.ONLINE, agentRepository.findById("a1").orElseThrow().getStatus());
    }

    @Test
    void heartbeatKeepsLeaseOutOfSweep() {
        data.agent("a1", AgentStatus.ONLINE);
        data.task("t1");
        String token = claimService.claim("t1", "a1");

        now = now.plusSeconds(200);
        claimService.heartbeat("t1", "a1", token);
        now = now.plusSeconds(200);

        assertEquals(0, claimService.sweepExpired());
        assertEquals(TaskStatus.CLAIMED, taskRepository.findById("t1").orElseThrow().getStatus());
    }

    @Test
    void dependentTaskBlockedUntilParentValidated() {
        data.agent("a1", AgentStatus.ONLINE);
        data.task("parent");
        data.task("child", "parent");

        DomainException ex = assertThrows(DomainException.class, () -> claimService.claim("child", "a1"));
        assertEquals("DEPENDENCY_NOT_READY", ex.getCode());
    }
}
