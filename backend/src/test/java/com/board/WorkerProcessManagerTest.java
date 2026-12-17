package com.board;

import com.board.domain.entity.Agent;
import com.board.domain.enums.AgentStatus;
import com.board.domain.repository.AgentRepository;
import com.board.domain.service.AgentService;
import com.board.infrastructure.config.WorkerProperties;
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
class WorkerProcessManagerTest {

    @Autowired
    WorkerProcessManager manager;
    @Autowired
    WorkerProperties properties;
    @Autowired
    AgentService agentService;
    @Autowired
    AgentRepository agentRepository;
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
    void autoStartIsDisabledUnderTestProfile() {
        assertFalse(properties.isAutoStart(),
                "单测环境必须关闭自动拉起，避免真的起 node 进程");
    }

    @Test
    void startReturnsFalseWhenAutoStartDisabled() {
        assertFalse(manager.start("any-agent", "name"));
        assertFalse(manager.isRunning("any-agent"));
    }

    @Test
    void stopOnUnknownAgentIsSafe() {
        assertFalse(manager.stop("never-started"));
    }

    @Test
    void isRunningIsFalseForUnknownAgent() {
        assertFalse(manager.isRunning("never-started"));
    }

    @Test
    void goOnlineDoesNotSpawnWhenAutoStartDisabled() {
        Agent agent = new Agent("a1", "name-a1", "CATDESK", "desc", "[]", "{}",
                AgentStatus.DISCOVERED, Instant.parse("2026-01-01T00:00:00Z"));
        agentRepository.save(agent);

        agentService.goOnline("a1");

        assertEquals(AgentStatus.ONLINE, agentRepository.findById("a1").orElseThrow().getStatus());
        assertFalse(manager.isRunning("a1"));
    }

    @Test
    void goOfflineIsSafeWhenNoWorkerWasStarted() {
        Agent agent = new Agent("a2", "name-a2", "CATDESK", "desc", "[]", "{}",
                AgentStatus.ONLINE, Instant.parse("2026-01-01T00:00:00Z"));
        agentRepository.save(agent);

        assertDoesNotThrow(() -> agentService.goOffline("a2"));
        assertEquals(AgentStatus.OFFLINE, agentRepository.findById("a2").orElseThrow().getStatus());
    }

    @Test
    void startIsIdempotentWhenAlreadyRunning() {
        WorkerProperties enabled = new WorkerProperties();
        enabled.setAutoStart(true);
        enabled.setScript("src/test/resources/fake-worker.mjs");
        enabled.setNodeCommand("node");
        enabled.setBaseUrl("http://localhost:8080");
        enabled.setLogDir("target/worker-logs");
        WorkerProcessManager real = new WorkerProcessManager(enabled);

        try {
            assertTrue(real.start("dup", "dup-agent"));
            assertTrue(real.isRunning("dup"));
            assertFalse(real.start("dup", "dup-agent"), "已在运行时不应重复拉起");
        } finally {
            real.stopAll();
        }
    }

    @Test
    void stopTerminatesRunningWorker() throws Exception {
        WorkerProperties enabled = new WorkerProperties();
        enabled.setAutoStart(true);
        enabled.setScript("src/test/resources/fake-worker.mjs");
        enabled.setNodeCommand("node");
        enabled.setBaseUrl("http://localhost:8080");
        enabled.setLogDir("target/worker-logs");
        WorkerProcessManager real = new WorkerProcessManager(enabled);

        real.start("kill", "kill-agent");
        assertTrue(real.isRunning("kill"));

        assertTrue(real.stop("kill"));
        assertFalse(real.isRunning("kill"));
        assertFalse(real.stop("kill"), "停止后再停止应返回 false");
    }

    @Test
    void missingScriptIsReportedNotThrown() {
        WorkerProperties enabled = new WorkerProperties();
        enabled.setAutoStart(true);
        enabled.setScript("src/test/resources/does-not-exist.mjs");
        WorkerProcessManager real = new WorkerProcessManager(enabled);

        assertFalse(real.start("ghost", "ghost-agent"));
        assertFalse(real.isRunning("ghost"));
    }

    @Test
    void stopAllClearsEveryWorker() {
        WorkerProperties enabled = new WorkerProperties();
        enabled.setAutoStart(true);
        enabled.setScript("src/test/resources/fake-worker.mjs");
        enabled.setNodeCommand("node");
        enabled.setBaseUrl("http://localhost:8080");
        enabled.setLogDir("target/worker-logs");
        WorkerProcessManager real = new WorkerProcessManager(enabled);

        real.start("w1", "w1");
        real.start("w2", "w2");
        assertTrue(real.isRunning("w1"));
        assertTrue(real.isRunning("w2"));

        real.stopAll();

        assertFalse(real.isRunning("w1"));
        assertFalse(real.isRunning("w2"));
    }
}
