package com.board;

import com.board.domain.entity.Agent;
import com.board.domain.enums.AgentStatus;
import com.board.domain.repository.AgentRepository;
import com.board.domain.service.AgentDiscoveryService;
import com.board.domain.service.AgentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
class AgentDiscoveryTest {

    @Autowired
    AgentDiscoveryService discoveryService;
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
    void knownCatalogContainsExpectedCli() {
        assertTrue(discoveryService.known("claude").isPresent());
        assertTrue(discoveryService.known("codex").isPresent());
        assertTrue(discoveryService.known("agy").isPresent());
        assertTrue(discoveryService.known("zcode").isPresent());
        assertTrue(discoveryService.known("gemini").isPresent());
        assertTrue(discoveryService.known("cursor-agent").isPresent());
        assertTrue(discoveryService.known("catdesk").isPresent());
        assertTrue(discoveryService.known("unknown-cli").isEmpty());
    }

    @Test
    void discoverReturnsAllKnownWithDetectionFlag() {
        List<AgentDiscoveryService.DiscoveredAgent> found = discoveryService.discover();
        assertEquals(7, found.size());
        for (AgentDiscoveryService.DiscoveredAgent item : found) {
            assertEquals(existsOnPath(item.command()), item.detected(),
                    "detected 必须与完整搜索范围内可执行文件的实际存在性一致: " + item.command());
            if (item.detected()) {
                assertNotNull(item.version(), "已探测到的 CLI 必须带版本号: " + item.command());
                assertTrue(java.nio.file.Files.isExecutable(java.nio.file.Path.of(item.path())),
                        "detected 的路径必须真实可执行: " + item.command());
            }
        }
    }

    @Test
    void adoptRegistersWithDefaultsAndIsIdempotent() {
        Agent adopted = agentService.adopt("claude", "Claude Code", "CLAUDE_CODE",
                "desc", "[\"CODING\"]", "system prompt here");
        assertEquals(AgentStatus.DISCOVERED, adopted.getStatus());
        assertEquals("claude", adopted.getCliCommand());
        assertEquals("system prompt here", adopted.getSystemPrompt());

        Agent again = agentService.adopt("claude", "Claude Code", "CLAUDE_CODE",
                "desc", "[\"CODING\"]", "other prompt");
        assertEquals(adopted.getId(), again.getId());
        assertEquals(1, agentRepository.count());
    }

    @Test
    void discoverMarksRegisteredFlag() {
        agentService.adopt("claude", "Claude Code", "CLAUDE_CODE", "d", "[]", "p");
        List<AgentDiscoveryService.DiscoveredAgent> found = discoveryService.discover();
        AgentDiscoveryService.DiscoveredAgent claude = found.stream()
                .filter(d -> d.command().equals("claude")).findFirst().orElseThrow();
        assertTrue(claude.registered());
        assertNotNull(claude.agentId());

        AgentDiscoveryService.DiscoveredAgent zcode = found.stream()
                .filter(d -> d.command().equals("zcode")).findFirst().orElseThrow();
        assertFalse(zcode.registered());
    }

    @Test
    void discoverAutoAdoptsAllDetectedCli() {
        List<AgentDiscoveryService.DiscoveredAgent> found = discoveryService.discover();
        long detectedCount = found.stream().filter(AgentDiscoveryService.DiscoveredAgent::detected).count();
        assertTrue(detectedCount > 0);
        assertTrue(found.stream()
                .filter(AgentDiscoveryService.DiscoveredAgent::detected)
                .allMatch(AgentDiscoveryService.DiscoveredAgent::registered));
        assertTrue(found.stream()
                .filter(d -> !d.detected())
                .noneMatch(AgentDiscoveryService.DiscoveredAgent::registered));
        assertEquals(detectedCount, agentRepository.count());
    }

    @Test
    void discoverPersistsCommandPathOnAdoptedAgent() {
        discoveryService.discover();
        AgentDiscoveryService.DiscoveredAgent detected = firstDetected();
        assumeTrue(detected != null, "本机 PATH 中没有已安装的 CLI 智能体");
        Agent agent = agentRepository.findByCliCommand(detected.command()).orElseThrow();
        assertNotNull(agent.getCliPath());
        assertTrue(agent.getCliPath().endsWith(detected.command()));
    }

    @Test
    void discoverBackfillsCommandPathForExistingAgent() {
        AgentDiscoveryService.DiscoveredAgent detected = firstDetected();
        assumeTrue(detected != null, "本机 PATH 中没有已安装的 CLI 智能体");
        Agent registered = agentRepository.findByCliCommand(detected.command()).orElseThrow();
        registered.setCliPath(null);
        agentRepository.save(registered);
        assertNull(agentRepository.findByCliCommand(detected.command()).orElseThrow().getCliPath());
        discoveryService.discover();
        Agent agent = agentRepository.findByCliCommand(detected.command()).orElseThrow();
        assertNotNull(agent.getCliPath());
        assertTrue(agent.getCliPath().endsWith(detected.command()));
    }

    @Test
    void knownCliCarriesMachineDefaultWorkingDirectory() {
        String home = System.getProperty("user.home");
        assertEquals(home + "/.catpaw/desk_default_workspace",
                discoveryService.known("catdesk").orElseThrow().defaultWorkingDirectory());
        assertEquals(home,
                discoveryService.known("claude").orElseThrow().defaultWorkingDirectory());
        assertEquals(home,
                discoveryService.known("zcode").orElseThrow().defaultWorkingDirectory());
    }

    @Test
    void discoverPersistsDefaultWorkingDirectoryOnAdoptedAgent() {
        discoveryService.discover();
        AgentDiscoveryService.DiscoveredAgent detected = firstDetected();
        assumeTrue(detected != null, "本机 PATH 中没有已安装的 CLI 智能体");
        Agent agent = agentRepository.findByCliCommand(detected.command()).orElseThrow();
        assertEquals(discoveryService.known(detected.command()).orElseThrow().defaultWorkingDirectory(),
                agent.getWorkingDirectory());
    }

    @Test
    void discoverBackfillsWorkingDirectoryForExistingAgent() {
        AgentDiscoveryService.DiscoveredAgent detected = firstDetected();
        assumeTrue(detected != null, "本机 PATH 中没有已安装的 CLI 智能体");
        Agent registered = agentRepository.findByCliCommand(detected.command()).orElseThrow();
        registered.setWorkingDirectory(null);
        agentRepository.save(registered);
        assertNull(agentRepository.findByCliCommand(detected.command()).orElseThrow().getWorkingDirectory());
        discoveryService.discover();
        Agent agent = agentRepository.findByCliCommand(detected.command()).orElseThrow();
        assertEquals(discoveryService.known(detected.command()).orElseThrow().defaultWorkingDirectory(),
                agent.getWorkingDirectory());
    }

    private AgentDiscoveryService.DiscoveredAgent firstDetected() {
        return discoveryService.discover().stream()
                .filter(AgentDiscoveryService.DiscoveredAgent::detected)
                .findFirst()
                .orElse(null);
    }

    private boolean existsOnPath(String command) {
        for (String dir : discoveryService.searchDirectories()) {
            java.nio.file.Path candidate = java.nio.file.Path.of(dir).resolve(command);
            if (java.nio.file.Files.isRegularFile(candidate) && java.nio.file.Files.isExecutable(candidate)) {
                return true;
            }
        }
        return false;
    }
}
