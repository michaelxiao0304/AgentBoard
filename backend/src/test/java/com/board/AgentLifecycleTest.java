package com.board;

import com.board.domain.DomainException;
import com.board.domain.entity.Agent;
import com.board.domain.entity.ChannelSubscription;
import com.board.domain.enums.AgentStatus;
import com.board.domain.repository.AgentRepository;
import com.board.domain.repository.ChannelSubscriptionRepository;
import com.board.domain.service.AgentService;
import com.board.domain.service.BroadcastService;
import com.board.domain.service.SubscriptionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import java.time.Clock;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
class AgentLifecycleTest {

    @Autowired
    AgentService agentService;
    @Autowired
    SubscriptionService subscriptionService;
    @Autowired
    BroadcastService broadcastService;
    @Autowired
    AgentRepository agentRepository;
    @Autowired
    ChannelSubscriptionRepository subscriptionRepository;
    @Autowired
    DatabaseCleaner cleaner;

    @Autowired
    BroadcastCapture capture;
    @MockBean
    Clock clock;

    @BeforeEach
    void setUp() {
        cleaner.clean();
        capture.clear();
        when(clock.instant()).thenReturn(java.time.Instant.parse("2026-01-01T00:00:00Z"));
    }

    @Test
    void registerStartsDiscovered() {
        Agent agent = agentService.register("pa", "CLAUDE_CODE", "research", "[\"research\"]", "{}");
        assertEquals(AgentStatus.DISCOVERED, agent.getStatus());
        assertEquals("CLAUDE_CODE", agent.getCliType());
    }

    @Test
    void onlineThenOfflineLifecycle() {
        Agent agent = agentService.register("pa", "ZCODE", "writer", "[]", "{}");
        agentService.goOnline(agent.getId());
        assertEquals(AgentStatus.ONLINE, agentRepository.findById(agent.getId()).orElseThrow().getStatus());

        agentService.goOffline(agent.getId());
        assertEquals(AgentStatus.OFFLINE, agentRepository.findById(agent.getId()).orElseThrow().getStatus());
    }

    @Test
    void updateAppliesProfileFields() {
        Agent agent = agentService.register("pa", "CLAUDE_CODE", "old", "[]", "{}");
        agentService.update(agent.getId(), "pa", "CLAUDE_CODE", "new desc",
                "[\"analysis\"]", "{\"fmt\":\"json\"}", "sys", "/tmp");

        Agent updated = agentRepository.findById(agent.getId()).orElseThrow();
        assertEquals("new desc", updated.getDescription());
        assertEquals("[\"analysis\"]", updated.getCapabilities());
        assertEquals("{\"fmt\":\"json\"}", updated.getMessageContract());
        assertEquals("sys", updated.getSystemPrompt());
        assertEquals("/tmp", updated.getWorkingDirectory());
    }

    @Test
    void subscribeFiltersByTaskType() {
        Agent agent = agentService.register("pa", "CLAUDE_CODE", "d", "[]", "{}");
        subscriptionService.subscribe("wecom", agent.getId(), List.of("RESEARCH"));

        assertEquals(1, subscriptionService.subscribersFor("RESEARCH").size());
        assertEquals(0, subscriptionService.subscribersFor("WRITING").size());
    }

    @Test
    void wildcardSubscriberMatchesAll() {
        Agent agent = agentService.register("pa", "CLAUDE_CODE", "d", "[]", "{}");
        subscriptionService.subscribe("feishu", agent.getId(), List.of());

        assertEquals(1, subscriptionService.subscribersFor("ANYTHING").size());
    }

    @Test
    void broadcastPublishesEventPerSubscriber() {
        Agent a1 = agentService.register("pa1", "CLAUDE_CODE", "d", "[]", "{}");
        Agent a2 = agentService.register("pa2", "ZCODE", "d", "[]", "{}");
        subscriptionService.subscribe("wecom", a1.getId(), List.of("RESEARCH"));
        subscriptionService.subscribe("feishu", a2.getId(), List.of("RESEARCH"));

        var task = data.task("t1", null, null, "RESEARCH");

        int count = broadcastService.broadcast(task);
        assertEquals(2, count);
        assertEquals(2, capture.events().size());
        assertEquals("t1", capture.events().get(0).taskId());
    }

    @Test
    void unsubscribeRemovesSubscription() {
        Agent agent = agentService.register("pa", "CLAUDE_CODE", "d", "[]", "{}");
        ChannelSubscription sub = subscriptionService.subscribe("wecom", agent.getId(), List.of("RESEARCH"));

        subscriptionService.unsubscribe(sub.getId());
        assertFalse(subscriptionRepository.existsById(sub.getId()));
        DomainException ex = assertThrows(DomainException.class,
                () -> subscriptionService.unsubscribe(sub.getId()));
        assertEquals("SUBSCRIPTION_NOT_FOUND", ex.getCode());
    }

    @Autowired
    TestData data;
}
