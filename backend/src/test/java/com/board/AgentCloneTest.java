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
class AgentCloneTest {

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
    void cloneCopiesConfigurationWithNewIdentity() {
        Agent source = agentService.register("CatDesk", "CATDESK", "desc", "[\"CODING\"]", "{}",
                "prompt", "catdesk", "/bin/catdesk", "/workspace");
        agentService.goOnline(source.getId());

        Agent copy = agentService.clone(source.getId(), null);

        assertNotEquals(source.getId(), copy.getId());
        assertEquals("CatDesk 副本", copy.getName());
        assertEquals(AgentStatus.DISCOVERED, copy.getStatus());
        assertEquals(source.getCliType(), copy.getCliType());
        assertNull(copy.getDescription());
        assertNull(copy.getCapabilities());
        assertNull(copy.getSystemPrompt());
        assertEquals(source.getMessageContract(), copy.getMessageContract());
        assertEquals(source.getCliCommand(), copy.getCliCommand());
        assertEquals(source.getCliPath(), copy.getCliPath());
        assertEquals(source.getWorkingDirectory(), copy.getWorkingDirectory());
        assertEquals(2, agentRepository.count());
        assertEquals(AgentStatus.ONLINE, agentRepository.findById(source.getId()).orElseThrow().getStatus());
    }

    @Test
    void cloneAcceptsCustomName() {
        Agent source = agentService.register("Base", "CODEX", "d", "[]", "{}");
        Agent copy = agentService.clone(source.getId(), "Worker-2");
        assertEquals("Worker-2", copy.getName());
    }

    @Test
    void multipleClonesSharedCliCommandDoNotBreakLookupOrBackfill() {
        Agent source = agentService.register("CatDesk", "CATDESK", "d", "[]", "{}",
                "p", "catdesk", "/bin/catdesk", "/workspace");
        agentService.clone(source.getId(), null);
        agentService.clone(source.getId(), null);

        assertEquals(3, agentRepository.count());
        Agent first = agentService.findFirstByCliCommand("catdesk").orElseThrow();
        assertNotNull(first);
        assertDoesNotThrow(() -> agentService.backfillCliPath("catdesk", "/new/catdesk"));
        assertDoesNotThrow(() -> agentService.backfillWorkingDirectory("catdesk", "/new/workspace"));
    }

    @Test
    void cloneUnknownAgentFails() {
        assertThrows(com.board.domain.DomainException.class, () -> agentService.clone("missing", null));
    }
}
