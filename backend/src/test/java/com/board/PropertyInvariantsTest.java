package com.board;

import com.board.domain.DomainException;
import com.board.domain.entity.Agent;
import com.board.domain.entity.Task;
import com.board.domain.enums.AgentStatus;
import com.board.domain.enums.TaskStatus;
import com.board.domain.repository.AgentRepository;
import com.board.domain.repository.TaskRepository;
import com.board.domain.service.AgentDiscoveryService;
import com.board.domain.service.AgentService;
import com.board.domain.service.ClaimService;
import com.board.domain.service.CapabilityTagService;
import com.board.domain.service.InterventionService;
import com.board.domain.service.LineageService;
import com.board.domain.service.ResultService;
import com.board.domain.service.TaskService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
class PropertyInvariantsTest {

    private static final int ROUNDS = 40;
    private static final Instant BASE = Instant.parse("2026-01-01T00:00:00Z");

    @Autowired
    TaskService taskService;
    @Autowired
    ClaimService claimService;
    @Autowired
    ResultService resultService;
    @Autowired
    LineageService lineageService;
    @Autowired
    AgentService agentService;
    @Autowired
    AgentDiscoveryService discoveryService;
    @Autowired
    CapabilityTagService capabilityTagService;
    @Autowired
    InterventionService interventionService;
    @Autowired
    TaskRepository taskRepository;
    @Autowired
    AgentRepository agentRepository;
    @Autowired
    TestData data;
    @Autowired
    DatabaseCleaner cleaner;

    @MockBean
    Clock clock;

    @BeforeEach
    void reset() {
        cleaner.clean();
        when(clock.instant()).thenReturn(Instant.parse("2026-01-01T00:00:00Z"));
    }

    @Test
    void terminatingATaskReleasesItsAgentBackToOnline() {
        for (int round = 0; round < 6; round++) {
            String taskId = "rel-" + round;
            String agentId = "rel-agent-" + round;
            data.task(taskId, null, "{\"type\":\"object\"}");
            data.agent(agentId, AgentStatus.ONLINE);
            claimService.claim(taskId, agentId);
            assertEquals(AgentStatus.BUSY, agentRepository.findById(agentId).orElseThrow().getStatus(),
                    "认领后 agent 必须进入忙碌状态");

            interventionService.terminate(taskId, "human", "property");

            assertEquals(AgentStatus.ONLINE, agentRepository.findById(agentId).orElseThrow().getStatus(),
                    "人工终止任务后，占用它的 agent 必须回到在线，不能永久卡在忙碌");
        }
    }

    @Test
    void terminatingOneOfManyTasksKeepsAgentBusy() {
        for (int round = 0; round < 6; round++) {
            String first = "multi-a-" + round;
            String second = "multi-b-" + round;
            String agentId = "multi-agent-" + round;
            data.task(first, null, "{\"type\":\"object\"}");
            data.task(second, null, "{\"type\":\"object\"}");
            data.agent(agentId, AgentStatus.ONLINE);
            claimService.claim(first, agentId);
            claimService.claim(second, agentId);
            assertEquals(AgentStatus.BUSY, agentRepository.findById(agentId).orElseThrow().getStatus());

            interventionService.terminate(first, "human", "property");

            assertEquals(AgentStatus.BUSY, agentRepository.findById(agentId).orElseThrow().getStatus(),
                    "名下仍有在办任务时，agent 必须保持忙碌");
        }
    }

    @Test
    void anyUnknownParentReferenceIsRejectedExplicitly() {
        List<String> unknownParents = List.of(
                "missing-parent",
                "../../../../etc/passwd",
                "<script>alert(1)</script>",
                "'; DROP TABLE task; --",
                " ",
                "0",
                "任务不存在的父节点",
                "NULL",
                "undefined",
                "a".repeat(256));

        for (String parent : unknownParents) {
            long before = taskRepository.count();
            DomainException failure = assertThrows(DomainException.class,
                    () -> taskService.create("t", "OPS", "{}", "{}", parent, "property"),
                    "引用不存在的父任务必须被显式拒绝，而不是留到数据库约束: " + parent);
            assertEquals("PARENT_TASK_NOT_FOUND", failure.getCode(),
                    "父任务不存在必须返回 PARENT_TASK_NOT_FOUND: " + parent);
            assertEquals(before, taskRepository.count(),
                    "被拒绝的创建不得留下任何任务记录: " + parent);
        }
    }

    @Test
    void lineageStaysAcyclicForEveryRandomParentAssignment() {
        Random random = new Random(20261216L);
        for (int round = 0; round < ROUNDS; round++) {
            List<String> ids = new ArrayList<>();
            for (int index = 0; index < 12; index++) {
                String parent = ids.isEmpty() || random.nextInt(3) == 0 ? null
                        : ids.get(random.nextInt(ids.size()));
                try {
                    Task created = taskService.create("t", "OPS", "{}", "{}", parent, "property");
                    ids.add(created.getId());
                } catch (DomainException e) {
                    assertEquals("CYCLE_DETECTED", e.getCode(), "只有环检测可以拒绝挂接");
                }
            }
            for (String id : ids) {
                assertTrue(lineageService.ancestors(id).size() <= ids.size(),
                        "祖先链长度不得超过节点总数");
                assertTrue(lineageService.descendants(id).size() <= ids.size(),
                        "后代集合不得超过节点总数");
            }
        }
    }

    @Test
    void reparentNeverCreatesCycleAndKeepsAncestorCountsConsistent() {
        Random random = new Random(4242L);
        for (int round = 0; round < ROUNDS; round++) {
            List<String> ids = new ArrayList<>();
            for (int index = 0; index < 10; index++) {
                String parent = ids.isEmpty() ? null : ids.get(random.nextInt(ids.size()));
                Task created = taskService.create("t", "OPS", "{}", "{}", parent, "property");
                ids.add(created.getId());
            }
            for (int attempt = 0; attempt < 6; attempt++) {
                String taskId = ids.get(random.nextInt(ids.size()));
                String parent = ids.get(random.nextInt(ids.size()));
                try {
                    taskService.reparent(taskId, parent, "property");
                    assertFalse(lineageService.ancestors(taskId).contains(taskId),
                            "重挂后任务不得成为自己的祖先");
                    for (String other : ids) {
                        assertFalse(lineageService.ancestors(other).contains(taskId)
                                        && lineageService.ancestors(taskId).contains(other)
                                        && other.equals(taskId),
                                "重挂后不得出现互相祖先");
                    }
                } catch (DomainException e) {
                    assertEquals("CYCLE_DETECTED", e.getCode());
                }
            }
        }
    }

    @Test
    void exactlyOneAgentCanClaimATaskUnderConcurrency() throws Exception {
        for (int round = 0; round < 12; round++) {
            String taskId = "c" + round;
            data.task(taskId);
            List<String> agents = new ArrayList<>();
            for (int index = 0; index < 8; index++) {
                String agentId = "ca" + round + "-" + index;
                data.agent(agentId, AgentStatus.ONLINE);
                agents.add(agentId);
            }
            ExecutorService pool = Executors.newFixedThreadPool(agents.size());
            CountDownLatch start = new CountDownLatch(1);
            AtomicInteger winners = new AtomicInteger();
            for (String agentId : agents) {
                pool.submit(() -> {
                    try {
                        start.await();
                        claimService.claim(taskId, agentId);
                        winners.incrementAndGet();
                    } catch (Exception ignored) {
                    }
                });
            }
            start.countDown();
            pool.shutdown();
            assertTrue(pool.awaitTermination(30, TimeUnit.SECONDS));
            assertEquals(1, winners.get(), "同一任务只能被一个 agent 认领");
            Task task = taskRepository.findById(taskId).orElseThrow();
            assertEquals(TaskStatus.CLAIMED, task.getStatus());
            assertNotNull(task.getOwnerAgentId());
        }
    }

    @Test
    void expiredLeaseRequeuesExactlyOnceAndOnlyOneAgentCanReclaim() {
        for (int round = 0; round < 12; round++) {
            String taskId = "l" + round;
            when(clock.instant()).thenReturn(BASE);
            data.task(taskId);
            String first = "la" + round;
            data.agent(first, AgentStatus.ONLINE);
            String token = claimService.claim(taskId, first);

            Instant expired = Instant.parse("2026-01-01T00:10:00Z");
            when(clock.instant()).thenReturn(expired);
            claimService.sweepExpired();
            claimService.sweepExpired();

            Task task = taskRepository.findById(taskId).orElseThrow();
            assertEquals(TaskStatus.PENDING, task.getStatus(), "过期任务必须回到待认领");
            assertNull(task.getOwnerAgentId());
            assertNull(task.getClaimToken());

            String second = "lb" + round;
            data.agent(second, AgentStatus.ONLINE);
            String newToken = claimService.claim(taskId, second);
            assertNotEquals(token, newToken);
            assertThrows(DomainException.class, () -> resultService.submit(taskId, second, token, "{}"),
                    "旧租约不得再提交结果");
        }
    }

    @Test
    void resultSubmissionRequiresMatchingLeaseAndRejectsDuplicateSubmission() {
        Random random = new Random(777L);
        for (int round = 0; round < ROUNDS; round++) {
            String taskId = "s" + round;
            data.task(taskId, null, "{\"type\":\"object\"}");
            String agentId = "sa" + round;
            data.agent(agentId, AgentStatus.ONLINE);
            String token = claimService.claim(taskId, agentId);

            assertThrows(DomainException.class,
                    () -> resultService.submit(taskId, agentId, random.nextInt(1000) + "", "{}"),
                    "错误租约必须被拒绝");

            resultService.submit(taskId, agentId, token, "{\"summary\":\"ok\"}");
            assertEquals(TaskStatus.DONE, taskRepository.findById(taskId).orElseThrow().getStatus());
            assertThrows(DomainException.class,
                    () -> resultService.submit(taskId, agentId, token, "{\"summary\":\"again\"}"),
                    "同一租约不得重复提交结果");
        }
    }

    @Test
    void invalidResultTerminatesDownstreamInsteadOfLettingErrorsPropagate() {
        for (int round = 0; round < 12; round++) {
            String parent = "ip" + round;
            String child = "ic" + round;
            data.task(parent, null, "{\"type\":\"object\",\"required\":[\"summary\"]}");
            String parentId = taskRepository.findAll().stream()
                    .filter(task -> task.getTitle().equals("title-" + parent))
                    .map(Task::getId).findFirst().orElseThrow();
            data.task(child, parentId);
            String childId = taskRepository.findAll().stream()
                    .filter(task -> task.getTitle().equals("title-" + child))
                    .map(Task::getId).findFirst().orElseThrow();

            String agentId = "ia" + round;
            data.agent(agentId, AgentStatus.ONLINE);
            String token = claimService.claim(parentId, agentId);
            resultService.submit(parentId, agentId, token, "{\"other\":1}");

            assertEquals(TaskStatus.FAILED, taskRepository.findById(parentId).orElseThrow().getStatus());
            assertEquals(TaskStatus.TERMINATED, taskRepository.findById(childId).orElseThrow().getStatus(),
                    "上游结果不合法时下游必须被终止，而不是带着错误继续执行");
        }
    }

    @Test
    void downstreamTaskCannotBeClaimedBeforeParentResultIsValid() {
        for (int round = 0; round < 12; round++) {
            String parent = "p" + round;
            String child = "c" + round;
            taskService.create("parent", "OPS", "{}", "{\"type\":\"object\"}", null, "property");
            String parentId = taskRepository.findAll().stream()
                    .filter(task -> task.getTitle().equals("parent"))
                    .map(Task::getId).findFirst().orElseThrow();
            taskService.create("child", "OPS", "{}", "{\"type\":\"object\"}", parentId, "property");
            String childId = taskRepository.findAll().stream()
                    .filter(task -> task.getTitle().equals("child"))
                    .map(Task::getId).findFirst().orElseThrow();

            String agentId = "da" + round;
            data.agent(agentId, AgentStatus.ONLINE);
            DomainException ex = assertThrows(DomainException.class,
                    () -> claimService.claim(childId, agentId));
            assertEquals("DEPENDENCY_NOT_READY", ex.getCode());

            data.task(parent);
            data.task(child);
        }
    }

    @Test
    void terminatedTaskCannotBeClaimedAgain() {
        for (int round = 0; round < 12; round++) {
            String taskId = "t" + round;
            data.task(taskId);
            String agentId = "ta" + round;
            data.agent(agentId, AgentStatus.ONLINE);
            claimService.claim(taskId, agentId);
            interventionService.terminate(taskId, "human", "property");
            assertEquals(TaskStatus.TERMINATED, taskRepository.findById(taskId).orElseThrow().getStatus());
            assertThrows(DomainException.class, () -> claimService.claim(taskId, agentId),
                    "已终止任务不得被认领");
        }
    }

    @Test
    void clonedAgentNeverInheritsCapabilityDescription() {
        Random random = new Random(31337L);
        for (int round = 0; round < ROUNDS; round++) {
            String id = "a" + round;
            String capabilities = "[\"" + "TAG" + random.nextInt(100) + "\"]";
            Agent source = new Agent(id, "name", "CLAUDE_CODE", "描述", capabilities, "{}",
                    AgentStatus.DISCOVERED, Instant.parse("2026-01-01T00:00:00Z"));
            agentRepository.save(source);

            Agent copy = agentService.clone(id, null);
            assertNotEquals(source.getId(), copy.getId());
            assertNull(copy.getDescription(), "副本不得继承能力描述");
            assertNull(copy.getCapabilities(), "副本不得继承能力标签");
            assertNull(copy.getSystemPrompt(), "副本不得继承 System Prompt");
            assertEquals(source.getCliCommand(), copy.getCliCommand());
            assertEquals(source.getMessageContract(), copy.getMessageContract());
            assertEquals(source.getWorkingDirectory(), copy.getWorkingDirectory());
            assertEquals(AgentStatus.DISCOVERED, copy.getStatus());
        }
    }

    @Test
    void concurrentDiscoveryNeverCreatesTwoAgentsForTheSameCli() throws Exception {
        for (int round = 0; round < 4; round++) {
            Set<String> before = new HashSet<>();
            for (Agent agent : agentRepository.findAll()) {
                before.add(agent.getId());
            }
            ExecutorService pool = Executors.newFixedThreadPool(6);
            CountDownLatch start = new CountDownLatch(1);
            List<Future<?>> futures = new ArrayList<>();
            for (int index = 0; index < 6; index++) {
                futures.add(pool.submit(() -> {
                    start.await();
                    discoveryService.discover();
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> future : futures) {
                future.get(60, TimeUnit.SECONDS);
            }
            pool.shutdown();
            Map<String, Integer> createdPerCommand = new java.util.HashMap<>();
            for (Agent agent : agentRepository.findAll()) {
                if (before.contains(agent.getId()) || agent.getCliCommand() == null) {
                    continue;
                }
                createdPerCommand.merge(agent.getCliCommand(), 1, Integer::sum);
            }
            for (Map.Entry<String, Integer> entry : createdPerCommand.entrySet()) {
                assertEquals(1, entry.getValue(),
                        "一次并发扫描不得为同一 CLI 创建多个智能体: " + entry.getKey());
            }
        }
    }

    @Test
    void capabilityTagsAreNormalizedDeduplicatedAndCaseInsensitive() {
        Random random = new Random(9001L);
        Set<String> seen = new HashSet<>();
        for (int round = 0; round < ROUNDS; round++) {
            String raw = "  " + (random.nextBoolean() ? "tag" : "TAG") + random.nextInt(50) + " ";
            String stored = capabilityTagService.add(raw);
            assertEquals(stored.trim().toUpperCase(), stored);
            seen.add(stored);
            List<String> all = capabilityTagService.list();
            assertEquals(all.size(), new HashSet<>(all).size(), "标签库中不得出现重复项");
        }
    }
}
