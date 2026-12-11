package com.board;

import com.board.domain.entity.Agent;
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
class AgentUpdateTest {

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
    void updateAllEditableFields() {
        Agent agent = agentService.register("pa", "CLAUDE_CODE", "desc", "[]", "{}");
        agentService.update(agent.getId(), "Research PA", "CODEX", "new desc",
                "[\"RESEARCH\"]", "{\"format\":\"json\"}", "You are a researcher.");

        Agent updated = agentRepository.findById(agent.getId()).orElseThrow();
        assertEquals("Research PA", updated.getName());
        assertEquals("CODEX", updated.getCliType());
        assertEquals("new desc", updated.getDescription());
        assertEquals("[\"RESEARCH\"]", updated.getCapabilities());
        assertEquals("{\"format\":\"json\"}", updated.getMessageContract());
        assertEquals("You are a researcher.", updated.getSystemPrompt());
    }

    @Test
    void updateIgnoresBlankNameAndCliType() {
        Agent agent = agentService.register("pa", "CLAUDE_CODE", "desc", "[]", "{}");
        agentService.update(agent.getId(), "  ", "", null, null, null, "prompt");

        Agent updated = agentRepository.findById(agent.getId()).orElseThrow();
        assertEquals("pa", updated.getName());
        assertEquals("CLAUDE_CODE", updated.getCliType());
        assertEquals("prompt", updated.getSystemPrompt());
    }
}
