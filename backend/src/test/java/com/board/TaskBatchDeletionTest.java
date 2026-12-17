package com.board;

import com.board.domain.DomainException;
import com.board.domain.enums.AgentStatus;
import com.board.domain.enums.TaskStatus;
import com.board.domain.repository.AuditLogRepository;
import com.board.domain.repository.TaskRepository;
import com.board.domain.repository.TaskResultRepository;
import com.board.domain.service.ClaimService;
import com.board.domain.service.InterventionService;
import com.board.domain.service.ResultService;
import com.board.domain.service.TaskDeletionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TaskBatchDeletionTest {

    private static final String SCHEMA = """
        {"type":"object","required":["summary"],"properties":{"summary":{"type":"string"}}}
        """;

    @Autowired
    TaskDeletionService deletionService;
    @Autowired
    ClaimService claimService;
    @Autowired
    ResultService resultService;
    @Autowired
    InterventionService interventionService;
    @Autowired
    TaskRepository taskRepository;
    @Autowired
    TaskResultRepository resultRepository;
    @Autowired
    AuditLogRepository auditLogRepository;
    @Autowired
    TestData data;
    @Autowired
    DatabaseCleaner cleaner;
    @Autowired
    MockMvc mvc;

    @MockBean
    Clock clock;

    @BeforeEach
    void setUp() {
        cleaner.clean();
        when(clock.instant()).thenReturn(Instant.parse("2026-01-01T00:00:00Z"));
    }

    @Test
    void deletesSeveralPendingTasks() {
        data.task("t1");
        data.task("t2");
        data.task("t3");

        assertEquals(3, deletionService.deleteAll(List.of("t1", "t2", "t3"), "human"));

        assertFalse(taskRepository.existsById("t1"));
        assertFalse(taskRepository.existsById("t2"));
        assertFalse(taskRepository.existsById("t3"));
    }

    @Test
    void deletesMixedDeletableStates() {
        data.task("pending");
        data.agent("a1", AgentStatus.ONLINE);
        data.task("done", null, SCHEMA);
        String token = claimService.claim("done", "a1");
        claimService.start("done", "a1", token);
        resultService.submit("done", "a1", token, "{\"summary\":\"ok\"}");
        data.task("terminated");
        String terminatedToken = claimService.claim("terminated", "a1");
        claimService.start("terminated", "a1", terminatedToken);
        interventionService.terminate("terminated", "stop", "human");

        assertEquals(3, deletionService.deleteAll(List.of("pending", "done", "terminated"), "human"));

        assertFalse(taskRepository.existsById("pending"));
        assertFalse(taskRepository.existsById("done"));
        assertFalse(taskRepository.existsById("terminated"));
        assertTrue(resultRepository.findByTaskId("done").isEmpty());
    }

    @Test
    void rejectsWholeBatchWhenOneTaskIsRunning() {
        data.task("t1");
        data.agent("a1", AgentStatus.ONLINE);
        data.task("t2");
        String token = claimService.claim("t2", "a1");
        claimService.start("t2", "a1", token);

        DomainException error = assertThrows(DomainException.class,
                () -> deletionService.deleteAll(List.of("t1", "t2"), "human"));

        assertEquals("TASK_ACTIVE", error.getCode());
        assertTrue(taskRepository.existsById("t1"));
        assertTrue(taskRepository.existsById("t2"));
    }

    @Test
    void rejectsBatchWhenDescendantOfSelectedTaskIsRunning() {
        data.task("root", null, SCHEMA);
        data.task("child", "root");
        data.agent("a1", AgentStatus.ONLINE);
        String rootToken = claimService.claim("root", "a1");
        claimService.start("root", "a1", rootToken);
        resultService.submit("root", "a1", rootToken, "{\"summary\":\"ok\"}");
        String childToken = claimService.claim("child", "a1");
        claimService.start("child", "a1", childToken);

        DomainException error = assertThrows(DomainException.class,
                () -> deletionService.deleteAll(List.of("root"), "human"));

        assertEquals("TASK_ACTIVE", error.getCode());
        assertTrue(taskRepository.existsById("root"));
        assertTrue(taskRepository.existsById("child"));
    }

    @Test
    void rejectsClaimedTaskInBatch() {
        data.task("t1");
        data.agent("a1", AgentStatus.ONLINE);
        data.task("t2");
        claimService.claim("t2", "a1");

        DomainException error = assertThrows(DomainException.class,
                () -> deletionService.deleteAll(List.of("t1", "t2"), "human"));

        assertEquals("TASK_ACTIVE", error.getCode());
        assertEquals(TaskStatus.CLAIMED, taskRepository.findById("t2").orElseThrow().getStatus());
    }

    @Test
    void cascadesAndDeduplicatesParentAndChildSelection() {
        data.task("root");
        data.task("child", "root");
        data.task("grand", "child");
        data.task("other");

        assertEquals(4, deletionService.deleteAll(List.of("root", "child", "other"), "human"));

        assertFalse(taskRepository.existsById("root"));
        assertFalse(taskRepository.existsById("child"));
        assertFalse(taskRepository.existsById("grand"));
        assertFalse(taskRepository.existsById("other"));
    }

    @Test
    void keepsUnselectedBranch() {
        data.task("root");
        data.task("child", "root");
        data.task("other");

        deletionService.deleteAll(List.of("root"), "human");

        assertTrue(taskRepository.existsById("other"));
        assertFalse(taskRepository.existsById("child"));
    }

    @Test
    void rejectsUnknownTaskInBatch() {
        data.task("t1");

        DomainException error = assertThrows(DomainException.class,
                () -> deletionService.deleteAll(List.of("t1", "nope"), "human"));

        assertEquals("TASK_NOT_FOUND", error.getCode());
        assertTrue(taskRepository.existsById("t1"));
    }

    @Test
    void rejectsEmptyBatch() {
        DomainException error = assertThrows(DomainException.class,
                () -> deletionService.deleteAll(List.of(), "human"));

        assertEquals("TASK_IDS_REQUIRED", error.getCode());
    }

    @Test
    void rejectsNullBatch() {
        DomainException error = assertThrows(DomainException.class,
                () -> deletionService.deleteAll(null, "human"));

        assertEquals("TASK_IDS_REQUIRED", error.getCode());
    }

    @Test
    void duplicateIdsAreCountedOnce() {
        data.task("t1");

        assertEquals(1, deletionService.deleteAll(List.of("t1", "t1"), "human"));

        assertFalse(taskRepository.existsById("t1"));
    }

    @Test
    void writesAuditForEachRoot() {
        data.task("t1");
        data.task("t2");

        deletionService.deleteAll(List.of("t1", "t2"), "human");

        assertTrue(auditLogRepository.findByTaskIdOrderByCreatedAtAsc("t1").stream()
                .anyMatch(log -> "TASK_DELETED".equals(log.getAction())));
        assertTrue(auditLogRepository.findByTaskIdOrderByCreatedAtAsc("t2").stream()
                .anyMatch(log -> "TASK_DELETED".equals(log.getAction())));
    }

    @Test
    void singleDeleteStillWorks() {
        data.task("t1");
        data.task("child", "t1");

        assertEquals(2, deletionService.delete("t1", "human"));

        assertFalse(taskRepository.existsById("t1"));
        assertFalse(taskRepository.existsById("child"));
    }

    @Test
    void apiDeletesBatch() throws Exception {
        data.task("t1");
        data.task("t2");

        mvc.perform(post("/api/tasks/batch-delete")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"taskIds\":[\"t1\",\"t2\"],\"operator\":\"human\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.removed").value(2));

        assertFalse(taskRepository.existsById("t1"));
        assertFalse(taskRepository.existsById("t2"));
    }

    @Test
    void apiDefaultsOperatorToHuman() throws Exception {
        data.task("t1");

        mvc.perform(post("/api/tasks/batch-delete")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"taskIds\":[\"t1\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.removed").value(1));

        assertTrue(auditLogRepository.findByTaskIdOrderByCreatedAtAsc("t1").stream()
                .anyMatch(log -> "human".equals(log.getActor())));
    }

    @Test
    void apiRejectsBatchWithRunningTask() throws Exception {
        data.task("t1");
        data.agent("a1", AgentStatus.ONLINE);
        data.task("t2");
        String token = claimService.claim("t2", "a1");
        claimService.start("t2", "a1", token);

        mvc.perform(post("/api/tasks/batch-delete")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"taskIds\":[\"t1\",\"t2\"]}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TASK_ACTIVE"));

        assertTrue(taskRepository.existsById("t1"));
        assertTrue(taskRepository.existsById("t2"));
    }

    @Test
    void apiRejectsEmptyBatch() throws Exception {
        mvc.perform(post("/api/tasks/batch-delete")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"taskIds\":[]}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TASK_IDS_REQUIRED"));
    }
}
