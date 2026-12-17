package com.board;

import com.board.domain.entity.Agent;
import com.board.domain.enums.AgentStatus;
import com.board.domain.repository.AgentRepository;
import com.board.domain.service.AgentService;
import com.board.infrastructure.config.WorkerProperties;
import com.board.infrastructure.worker.WorkerBootstrap;
import com.board.infrastructure.worker.WorkerProcessManager;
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
class WorkerBootstrapTest {

    @Autowired
    AgentService agentService;
    @Autowired
    AgentRepository agentRepository;
    @Autowired
    WorkerBootstrap bootstrap;
    @Autowired
    DatabaseCleaner cleaner;

    @MockBean
    Clock clock;

    static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    @BeforeEach
    void setUp() {
        cleaner.clean();
        when(clock.instant()).thenReturn(NOW);
    }

    private Agent agent(String id, AgentStatus status, Instant lastSeen) {
        Agent agent = new Agent(id, "name-" + id, "CATDESK", "desc", "[]", "{}", status, lastSeen);
        return agentRepository.save(agent);
    }

    private WorkerProperties enabledProperties() {
        WorkerProperties properties = new WorkerProperties();
        properties.setAutoStart(true);
        properties.setScript("src/test/resources/fake-worker.mjs");
        properties.setNodeCommand("node");
        properties.setBaseUrl("http://localhost:8080");
        properties.setLogDir("target/worker-logs");
        return properties;
    }

    @Test
    void resumeActiveRefreshesLastSeenForOnlineAndBusy() {
        agent("on", AgentStatus.ONLINE, NOW.minusSeconds(3600));
        agent("busy", AgentStatus.BUSY, NOW.minusSeconds(3600));

        var active = agentService.resumeActive();

        assertEquals(2, active.size());
        assertEquals(NOW, agentRepository.findById("on").orElseThrow().getLastSeenAt());
        assertEquals(NOW, agentRepository.findById("busy").orElseThrow().getLastSeenAt());
    }

    @Test
    void resumeActiveIgnoresDiscoveredAndOffline() {
        agent("disc", AgentStatus.DISCOVERED, NOW.minusSeconds(3600));
        agent("off", AgentStatus.OFFLINE, NOW.minusSeconds(3600));

        assertTrue(agentService.resumeActive().isEmpty());
        assertEquals(NOW.minusSeconds(3600),
                agentRepository.findById("disc").orElseThrow().getLastSeenAt());
        assertEquals(NOW.minusSeconds(3600),
                agentRepository.findById("off").orElseThrow().getLastSeenAt());
    }

    @Test
    void resumeActiveIsEmptyWhenNoAgent() {
        assertTrue(agentService.resumeActive().isEmpty());
    }

    @Test
    void bootstrapStartsWorkerForOnlineAgent() {
        agent("on", AgentStatus.ONLINE, NOW.minusSeconds(3600));
        WorkerProcessManager manager = new WorkerProcessManager(enabledProperties());

        try {
            new WorkerBootstrap(agentService, manager, enabledProperties()).run(null);
            assertTrue(manager.isRunning("on"));
        } finally {
            manager.stopAll();
        }
    }

    @Test
    void bootstrapStartsWorkerForBusyAgent() {
        agent("busy", AgentStatus.BUSY, NOW.minusSeconds(3600));
        WorkerProcessManager manager = new WorkerProcessManager(enabledProperties());

        try {
            new WorkerBootstrap(agentService, manager, enabledProperties()).run(null);
            assertTrue(manager.isRunning("busy"));
        } finally {
            manager.stopAll();
        }
    }

    @Test
    void bootstrapSkipsInactiveAgents() {
        agent("disc", AgentStatus.DISCOVERED, NOW);
        agent("off", AgentStatus.OFFLINE, NOW);
        WorkerProcessManager manager = new WorkerProcessManager(enabledProperties());

        try {
            new WorkerBootstrap(agentService, manager, enabledProperties()).run(null);
            assertFalse(manager.isRunning("disc"));
            assertFalse(manager.isRunning("off"));
        } finally {
            manager.stopAll();
        }
    }

    @Test
    void bootstrapDoesNothingWhenAutoStartDisabled() {
        agent("on", AgentStatus.ONLINE, NOW);
        WorkerProperties disabled = enabledProperties();
        disabled.setAutoStart(false);
        WorkerProcessManager manager = new WorkerProcessManager(disabled);

        new WorkerBootstrap(agentService, manager, disabled).run(null);

        assertFalse(manager.isRunning("on"));
    }

    @Test
    void bootstrapIsIdempotentAcrossRestarts() {
        agent("on", AgentStatus.ONLINE, NOW);
        WorkerProperties properties = enabledProperties();
        WorkerProcessManager manager = new WorkerProcessManager(properties);

        try {
            new WorkerBootstrap(agentService, manager, properties).run(null);
            new WorkerBootstrap(agentService, manager, properties).run(null);
            assertTrue(manager.isRunning("on"));
        } finally {
            manager.stopAll();
        }
    }

    @Test
    void bootstrapSurvivesMissingScript() {
        agent("on", AgentStatus.ONLINE, NOW);
        WorkerProperties broken = enabledProperties();
        broken.setScript("src/test/resources/does-not-exist.mjs");
        WorkerProcessManager manager = new WorkerProcessManager(broken);

        assertDoesNotThrow(() -> new WorkerBootstrap(agentService, manager, broken).run(null));
        assertFalse(manager.isRunning("on"));
    }

    @Test
    void springManagedBootstrapIsDisabledUnderTestProfile() {
        agent("on", AgentStatus.ONLINE, NOW);

        bootstrap.run(null);

        assertEquals(AgentStatus.ONLINE, agentRepository.findById("on").orElseThrow().getStatus());
    }
}
