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
        assertTrue(found.stream().anyMatch(d -> d.command().equals("claude") && d.detected()));
        assertTrue(found.stream().anyMatch(d -> d.command().equals("catdesk") && d.detected()));
        assertTrue(found.stream().anyMatch(d -> d.command().equals("zcode") && !d.detected()));
        assertTrue(found.stream().anyMatch(d -> d.version() != null));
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
        Agent catdesk = agentRepository.findByCliCommand("catdesk").orElseThrow();
        assertNotNull(catdesk.getCliPath());
        assertTrue(catdesk.getCliPath().endsWith("catdesk"));
    }

    @Test
    void discoverBackfillsCommandPathForExistingAgent() {
        agentService.adopt("catdesk", "CatDesk", "CATDESK", "d", "[]", "p");
        assertNull(agentRepository.findByCliCommand("catdesk").orElseThrow().getCliPath());
        discoveryService.discover();
        Agent catdesk = agentRepository.findByCliCommand("catdesk").orElseThrow();
        assertNotNull(catdesk.getCliPath());
        assertTrue(catdesk.getCliPath().endsWith("catdesk"));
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
        String home = System.getProperty("user.home");
        Agent catdesk = agentRepository.findByCliCommand("catdesk").orElseThrow();
        assertEquals(home + "/.catpaw/desk_default_workspace", catdesk.getWorkingDirectory());
        Agent claude = agentRepository.findByCliCommand("claude").orElseThrow();
        assertEquals(home, claude.getWorkingDirectory());
    }

    @Test
    void discoverBackfillsWorkingDirectoryForExistingAgent() {
        agentService.adopt("catdesk", "CatDesk", "CATDESK", "d", "[]", "p");
        assertNull(agentRepository.findByCliCommand("catdesk").orElseThrow().getWorkingDirectory());
        discoveryService.discover();
        Agent catdesk = agentRepository.findByCliCommand("catdesk").orElseThrow();
        assertEquals(System.getProperty("user.home") + "/.catpaw/desk_default_workspace",
                catdesk.getWorkingDirectory());
    }
}
