package com.board;

import com.board.domain.DomainException;
import com.board.domain.entity.Agent;
import com.board.domain.enums.AgentStatus;
import com.board.domain.service.CliAgentGateway;
import com.board.infrastructure.config.CliProtocolProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class CliGatewayEdgeTest {

    @Autowired
    CliProtocolProperties properties;
    @Autowired
    ObjectMapper objectMapper;

    Agent catdesk;
    List<String> lastArgv;

    @BeforeEach
    void setUp() {
        catdesk = new Agent("a1", "CatDesk", "CATDESK", "d", "[]", "{}",
                "p", "catdesk", null, "/tmp/work",
                AgentStatus.DISCOVERED, Instant.parse("2026-01-01T00:00:00Z"));
        lastArgv = null;
    }

    private CliAgentGateway gateway(int exit, String stdout, String stderr) {
        return new CliAgentGateway(properties, objectMapper, (argv, timeout) -> {
            lastArgv = argv;
            return new CliAgentGateway.CommandResult(exit, stdout, stderr);
        });
    }

    @Test
    void usesConfiguredExecutableWhenNoCliPath() {
        gateway(0, "Conversation: c1\n", "").send(catdesk, "hi");
        assertEquals("catdesk", lastArgv.get(0));
    }

    @Test
    void nonZeroExitThrowsEvenWhenConversationPresent() {
        CliAgentGateway gw = gateway(2, "Conversation: c1", "boom");
        DomainException ex = assertThrows(DomainException.class, () -> gw.send(catdesk, "hi"));
        assertEquals("CLI_EXEC_FAILED", ex.getCode());
    }

    @Test
    void sendWithoutAnyConversationIdThrows() {
        CliAgentGateway gw = gateway(0, "no ids here", "");
        DomainException ex = assertThrows(DomainException.class, () -> gw.send(catdesk, "hi"));
        assertEquals("CLI_NO_CONVERSATION", ex.getCode());
    }

    @Test
    void sessionIdFallbacksToConversationWhenSessionMissing() {
        CliAgentGateway.Invocation invocation = gateway(0, "Conversation: conv-only\n", "").send(catdesk, "hi");
        assertNull(invocation.sessionId());
        assertEquals("conv-only", invocation.conversationId());
    }

    @Test
    void resultBlankOrNullReturnsNull() {
        assertNull(gateway(0, "  \n", "").result(catdesk, "c1"));
        assertNull(gateway(0, "null", "").result(catdesk, "c1"));
        assertNull(gateway(0, "", "").result(catdesk, "c1"));
    }

    @Test
    void resultWhitespaceIsTrimmed() {
        assertEquals("{\"x\":1}", gateway(0, "  {\"x\":1}  \n", "").result(catdesk, "c1"));
    }

    @Test
    void statusMissingFieldsDefaults() {
        CliAgentGateway.CliStatus status = gateway(0, "{\"status\":\"busy\"}", "").status(catdesk, "c1");
        assertEquals("busy", status.status());
        assertEquals(0, status.messageCount());
        assertEquals(0, status.duration());
        assertFalse(status.idle());
    }

    @Test
    void statusWithNullStatusIsNotIdle() {
        CliAgentGateway.CliStatus status = gateway(0, "{\"status\":null}", "").status(catdesk, "c1");
        assertNull(status.status());
        assertFalse(status.idle());
    }

    @Test
    void malformedJsonThrowsBadOutput() {
        assertBadOutput(() -> gateway(0, "not-json", "").status(catdesk, "c1"));
        assertBadOutput(() -> gateway(0, "[]", "").status(catdesk, "c1"));
        assertBadOutput(() -> gateway(0, "{}", "").messages(catdesk, "c1"));
    }

    @Test
    void messagesParsesMissingFieldsAsNull() {
        List<CliAgentGateway.CliMessage> messages =
                gateway(0, "[{\"role\":\"assistant\"}]", "").messages(catdesk, "c1");
        assertEquals(1, messages.size());
        assertNull(messages.get(0).id());
        assertEquals("assistant", messages.get(0).role());
        assertNull(messages.get(0).content());
        assertFalse(messages.get(0).finished());
    }

    @Test
    void unknownProtocolThrows() {
        Agent unknown = new Agent("a2", "Unknown", "OTHER", "d", "[]", "{}",
                "p", "unknown-cli", null, null,
                AgentStatus.DISCOVERED, Instant.parse("2026-01-01T00:00:00Z"));
        DomainException ex = assertThrows(DomainException.class,
                () -> gateway(0, "", "").send(unknown, "hi"));
        assertEquals("CLI_PROTOCOL_NOT_FOUND", ex.getCode());
    }

    @Test
    void unknownUsageReturnsNull() {
        assertNull(new CliAgentGateway(properties, objectMapper, (a, t) ->
                new CliAgentGateway.CommandResult(0, "", "")).usage("unknown-cli"));
    }

    private void assertBadOutput(Runnable action) {
        DomainException ex = assertThrows(DomainException.class, action::run);
        assertEquals("CLI_BAD_OUTPUT", ex.getCode());
    }
}
