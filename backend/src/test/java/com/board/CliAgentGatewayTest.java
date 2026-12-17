package com.board;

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
class CliAgentGatewayTest {

    @Autowired
    CliProtocolProperties properties;
    @Autowired
    ObjectMapper objectMapper;

    CliAgentGateway gateway;
    Agent catdesk;
    List<String> lastArgv;

    @BeforeEach
    void setUp() {
        catdesk = new Agent("a1", "CatDesk", "CATDESK", "d", "[]", "{}",
                "p", "catdesk", "/Users/xiaobin/.catdesk/bin/catdesk",
                "/Users/xiaobin/.catpaw/desk_default_workspace",
                AgentStatus.DISCOVERED, Instant.parse("2026-01-01T00:00:00Z"));
        lastArgv = null;
    }

    private CliAgentGateway gatewayReturning(String stdout) {
        return new CliAgentGateway(properties, objectMapper, (argv, timeout) -> {
            lastArgv = argv;
            return new CliAgentGateway.CommandResult(0, stdout, "");
        });
    }

    @Test
    void catdeskProtocolIsConfigured() {
        CliProtocolProperties.CliProtocol protocol = properties.protocols().get("catdesk");
        assertNotNull(protocol);
        assertEquals("catdesk", protocol.executable());
        assertEquals(List.of("send", "--dir", "{workingDirectory}", "{message}"), protocol.sendArgs());
        assertEquals(List.of("query", "status", "-c", "{conversationId}"), protocol.statusArgs());
        assertEquals(List.of("query", "result", "-c", "{conversationId}"), protocol.resultArgs());
        assertEquals(List.of("query", "messages", "-c", "{conversationId}"), protocol.messagesArgs());
        assertTrue(protocol.usage().contains("catdesk send"));
        assertTrue(protocol.usage().contains("catdesk query status"));
    }

    @Test
    void sendExecutesProtocolAndExtractsConversationId() {
        String out = "Session: f6aa0560-2acc-4f9c-9c7b-27fcdccf0fe3\nConversation: f6aa0560-2acc-4f9c-9c7b-27fcdccf0fe3\n";
        gateway = gatewayReturning(out);

        CliAgentGateway.Invocation invocation = gateway.send(catdesk, "这是一个测试");

        assertEquals(List.of(catdesk.getCliPath(), "send", "--dir",
                catdesk.getWorkingDirectory(), "这是一个测试"), lastArgv);
        assertEquals("f6aa0560-2acc-4f9c-9c7b-27fcdccf0fe3", invocation.conversationId());
        assertEquals("f6aa0560-2acc-4f9c-9c7b-27fcdccf0fe3", invocation.sessionId());
    }

    @Test
    void sendExtractsConversationIdFromStderr() {
        gateway = new CliAgentGateway(properties, objectMapper, (argv, timeout) -> {
            lastArgv = argv;
            return new CliAgentGateway.CommandResult(0, "",
                    "Session: c9\nConversation: c9\n");
        });

        CliAgentGateway.Invocation invocation = gateway.send(catdesk, "hi");

        assertEquals("c9", invocation.conversationId());
        assertEquals("c9", invocation.sessionId());
    }

    @Test
    void sendWithoutWorkingDirectoryOmitsDirArg() {
        catdesk = new Agent("a1", "CatDesk", "CATDESK", "d", "[]", "{}",
                "p", "catdesk", "/Users/xiaobin/.catdesk/bin/catdesk",
                null, AgentStatus.DISCOVERED, Instant.parse("2026-01-01T00:00:00Z"));
        gateway = gatewayReturning("Conversation: c1\n");

        gateway.send(catdesk, "hi");

        assertEquals(List.of(catdesk.getCliPath(), "send", "hi"), lastArgv);
    }

    @Test
    void statusParsesIdleAndCounts() {
        String out = "{\"status\":\"idle\",\"conversationId\":\"c1\",\"sessionId\":\"c1\",\"messageCount\":4,\"duration\":0}";
        gateway = gatewayReturning(out);

        CliAgentGateway.CliStatus status = gateway.status(catdesk, "c1");

        assertEquals(List.of(catdesk.getCliPath(), "query", "status", "-c", "c1"), lastArgv);
        assertEquals("idle", status.status());
        assertEquals(4, status.messageCount());
        assertTrue(status.idle());
    }

    @Test
    void resultNullMeansNotReady() {
        gateway = gatewayReturning("null");
        assertNull(gateway.result(catdesk, "c1"));
        assertEquals(List.of(catdesk.getCliPath(), "query", "result", "-c", "c1"), lastArgv);
    }

    @Test
    void messagesParsesRoles() {
        String out = "[{\"id\":\"1\",\"role\":\"user\",\"content\":\"hi\",\"finished\":true},"
                + "{\"id\":\"2\",\"role\":\"assistant\",\"content\":\"hello\",\"finished\":true}]";
        gateway = gatewayReturning(out);

        List<CliAgentGateway.CliMessage> messages = gateway.messages(catdesk, "c1");

        assertEquals(List.of(catdesk.getCliPath(), "query", "messages", "-c", "c1"), lastArgv);
        assertEquals(2, messages.size());
        assertEquals("user", messages.get(0).role());
        assertEquals("assistant", messages.get(1).role());
    }

    @Test
    void messagesExposeReasoningToolAndCustomRecords() {
        String out = "[{\"id\":\"a\",\"role\":\"assistant\",\"finished\":true,"
                + "\"reasoning\":\"{\\\"content\\\":\\\"thinking hard\\\"}\"},"
                + "{\"id\":\"b\",\"role\":\"tool\",\"toolName\":\"read_file\",\"status\":\"error\","
                + "\"toolResult\":\"File does not exist\",\"finished\":true},"
                + "{\"id\":\"c\",\"role\":\"assistant\",\"content\":\"\","
                + "\"meta\":{\"customType\":\"agent_duration\",\"data\":{\"durationMs\":28000}}}]";
        gateway = gatewayReturning(out);

        List<CliAgentGateway.CliMessage> messages = gateway.messages(catdesk, "c1");

        assertEquals("thinking hard", messages.get(0).reasoning());
        assertNull(messages.get(0).content());
        assertEquals("read_file", messages.get(1).toolName());
        assertEquals("error", messages.get(1).toolStatus());
        assertEquals("File does not exist", messages.get(1).toolResult());
        assertEquals("agent_duration", messages.get(2).customType());
        assertEquals("{\"durationMs\":28000}", messages.get(2).customData());
    }

    @Test
    void messagesKeepPlainTextReasoning() {
        gateway = gatewayReturning("[{\"id\":\"a\",\"role\":\"assistant\",\"reasoning\":\"plain thought\"}]");

        assertEquals("plain thought", gateway.messages(catdesk, "c1").get(0).reasoning());
    }

    @Test
    void messagesReadObjectFormReasoning() {
        gateway = gatewayReturning("[{\"id\":\"a\",\"role\":\"assistant\","
                + "\"reasoning\":{\"content\":\"thinking hard\"}}]");

        assertEquals("thinking hard", gateway.messages(catdesk, "c1").get(0).reasoning());
    }
}
