package com.board;

import com.board.domain.entity.Agent;
import com.board.domain.enums.AgentStatus;
import com.board.domain.repository.AgentRepository;
import com.board.domain.service.AgentService;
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
class AgentHeartbeatSweepTest {

    @Autowired
    AgentService agentService;
    @Autowired
    AgentRepository agentRepository;
    @Autowired
    DatabaseCleaner cleaner;

    @MockBean
    Clock clock;

    private static final Instant NOW = Instant.parse("2026-01-01T00:10:00Z");

    @BeforeEach
    void setUp() {
        cleaner.clean();
        when(clock.instant()).thenReturn(NOW);
    }

    private Agent agent(String id, AgentStatus status, Instant lastSeenAt) {
        Agent agent = new Agent(id, "name-" + id, "CATDESK", "desc", "[]", "{}",
                status, lastSeenAt);
        return agentRepository.save(agent);
    }

    @Test
    void staleOnlineAgentIsDemotedToOffline() {
        agent("stale", AgentStatus.ONLINE, NOW.minusSeconds(120));

        int swept = agentService.sweepStale();

        assertEquals(1, swept);
        assertEquals(AgentStatus.OFFLINE, agentRepository.findById("stale").orElseThrow().getStatus());
    }

    @Test
    void staleBusyAgentIsDemotedToOffline() {
        agent("busy", AgentStatus.BUSY, NOW.minusSeconds(120));

        int swept = agentService.sweepStale();

        assertEquals(1, swept);
        assertEquals(AgentStatus.OFFLINE, agentRepository.findById("busy").orElseThrow().getStatus());
    }

    @Test
    void freshAgentSurvivesSweep() {
        agent("fresh", AgentStatus.ONLINE, NOW.minusSeconds(10));

        int swept = agentService.sweepStale();

        assertEquals(0, swept);
        assertEquals(AgentStatus.ONLINE, agentRepository.findById("fresh").orElseThrow().getStatus());
    }

    @Test
    void agentExactlyAtTimeoutIsNotYetSwept() {
        agent("edge", AgentStatus.ONLINE, NOW.minusSeconds(60));

        int swept = agentService.sweepStale();

        assertEquals(0, swept);
        assertEquals(AgentStatus.ONLINE, agentRepository.findById("edge").orElseThrow().getStatus());
    }

    @Test
    void agentJustPastTimeoutIsSwept() {
        agent("past", AgentStatus.ONLINE, NOW.minusSeconds(61));

        int swept = agentService.sweepStale();

        assertEquals(1, swept);
        assertEquals(AgentStatus.OFFLINE, agentRepository.findById("past").orElseThrow().getStatus());
    }

    @Test
    void discoveredAndOfflineAgentsAreNeverSwept() {
        agent("discovered", AgentStatus.DISCOVERED, NOW.minusSeconds(600));
        agent("offline", AgentStatus.OFFLINE, NOW.minusSeconds(600));

        int swept = agentService.sweepStale();

        assertEquals(0, swept);
        assertEquals(AgentStatus.DISCOVERED,
                agentRepository.findById("discovered").orElseThrow().getStatus());
        assertEquals(AgentStatus.OFFLINE,
                agentRepository.findById("offline").orElseThrow().getStatus());
    }

    @Test
    void agentWithNullLastSeenIsSwept() {
        Agent agent = new Agent("nullseen", "name", "CATDESK", "desc", "[]", "{}",
                AgentStatus.ONLINE, NOW);
        agentRepository.save(agent);
        agentRepository.findById("nullseen").ifPresent(a -> {
            try {
                var field = Agent.class.getDeclaredField("lastSeenAt");
                field.setAccessible(true);
                field.set(a, null);
                agentRepository.save(a);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        int swept = agentService.sweepStale();

        assertEquals(1, swept);
        assertEquals(AgentStatus.OFFLINE, agentRepository.findById("nullseen").orElseThrow().getStatus());
    }

    @Test
    void heartbeatKeepsAgentOutOfSweep() {
        agent("beating", AgentStatus.ONLINE, NOW.minusSeconds(120));

        agentService.heartbeat("beating");
        int swept = agentService.sweepStale();

        assertEquals(0, swept);
        assertEquals(AgentStatus.ONLINE, agentRepository.findById("beating").orElseThrow().getStatus());
    }

    @Test
    void sweepIsIdempotent() {
        agent("once", AgentStatus.ONLINE, NOW.minusSeconds(120));

        assertEquals(1, agentService.sweepStale());
        assertEquals(0, agentService.sweepStale());
    }

    @Test
    void sweepingOneAgentLeavesOthersUntouched() {
        agent("dead", AgentStatus.ONLINE, NOW.minusSeconds(120));
        agent("alive", AgentStatus.ONLINE, NOW.minusSeconds(5));

        agentService.sweepStale();

        assertEquals(AgentStatus.OFFLINE, agentRepository.findById("dead").orElseThrow().getStatus());
        assertEquals(AgentStatus.ONLINE, agentRepository.findById("alive").orElseThrow().getStatus());
    }
}
