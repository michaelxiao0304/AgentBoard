package com.board;

import com.board.domain.DomainException;
import com.board.domain.entity.Task;
import com.board.domain.enums.AgentStatus;
import com.board.domain.enums.TaskStatus;
import com.board.domain.repository.TaskRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BoardApiTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    TaskRepository taskRepository;
    @Autowired
    com.board.domain.service.AgentDiscoveryService discoveryService;
    @Autowired
    TestData data;
    @Autowired
    DatabaseCleaner cleaner;

    @BeforeEach
    void setUp() {
        cleaner.clean();
    }

    @Test
    void healthReturnsUp() throws Exception {
        mvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void capabilityTagsEndpoints() throws Exception {
        mvc.perform(post("/api/capability-tags")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"  security  \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("SECURITY"));

        mvc.perform(get("/api/capability-tags"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@ == 'SECURITY')]").exists());

        mvc.perform(post("/api/capability-tags")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"SECURITY\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("SECURITY"));

        mvc.perform(get("/api/capability-tags"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void createTaskAndListAndGetById() throws Exception {
        mvc.perform(post("/api/tasks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"api-task\",\"taskType\":\"GENERIC\",\"actor\":\"human\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("api-task"))
                .andExpect(jsonPath("$.status").value("PENDING"));

        mvc.perform(get("/api/tasks"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("api-task"));

        String id = taskRepository.findAll().get(0).getId();
        mvc.perform(get("/api/tasks/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id));
    }

    @Test
    void creatingTaskWithUnknownParentReturnsClientErrorInsteadOfServerError() throws Exception {
        long before = taskRepository.count();

        mvc.perform(post("/api/tasks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"orphan\",\"taskType\":\"GENERIC\",\"actor\":\"human\","
                                + "\"parentTaskId\":\"../../../../etc/passwd\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PARENT_TASK_NOT_FOUND"));

        assertEquals(before, taskRepository.count(), "被拒绝的创建不得留下任务记录");
    }

    @Test
    void taskResultLineageAndAuditEndpoints() throws Exception {
        Task task = data.task("t-api");
        mvc.perform(get("/api/tasks/t-api/results")).andExpect(status().isOk()).andExpect(jsonPath("$").isArray());
        mvc.perform(get("/api/tasks/t-api/lineage"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ancestors").isArray())
                .andExpect(jsonPath("$.descendants").isArray());
        mvc.perform(get("/api/tasks/t-api/audit")).andExpect(status().isOk()).andExpect(jsonPath("$").isArray());
    }

    @Test
    void claimStartHeartbeatAndResultFlow() throws Exception {
        data.task("flow", null, "{}");
        data.agent("a-api", AgentStatus.ONLINE);

        String body = mvc.perform(post("/api/tasks/flow/claim")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"agentId\":\"a-api\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String token = body.replaceAll(".*\"token\":\"([^\"]+)\".*", "$1");

        mvc.perform(post("/api/tasks/flow/start")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"agentId\":\"a-api\",\"token\":\"" + token + "\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/tasks/flow/heartbeat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"agentId\":\"a-api\",\"token\":\"" + token + "\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/tasks/flow/result")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"agentId\":\"a-api\",\"token\":\"" + token + "\",\"payload\":\"{}\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.schemaValid").value(true));

        mvc.perform(get("/api/tasks/flow"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DONE"));
    }

    @Test
    void agentRegisterUpdateAndLifecycleEndpoints() throws Exception {
        String body = mvc.perform(post("/api/agents/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"api-agent\",\"cliType\":\"CLAUDE_CODE\",\"description\":\"d\","
                                + "\"capabilities\":\"[]\",\"messageContract\":\"{}\",\"systemPrompt\":\"p\","
                                + "\"cliCommand\":\"claude\",\"workingDirectory\":\"/tmp\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workingDirectory").value("/tmp"))
                .andReturn().getResponse().getContentAsString();
        String id = body.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");

        mvc.perform(put("/api/agents/" + id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"renamed\",\"cliType\":\"CLAUDE_CODE\",\"description\":\"d2\","
                                + "\"capabilities\":\"[]\",\"messageContract\":\"{}\",\"systemPrompt\":\"p2\","
                                + "\"workingDirectory\":\"/var\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/agents/" + id + "/online")).andExpect(status().isOk());
        mvc.perform(post("/api/agents/" + id + "/heartbeat")).andExpect(status().isOk());
        mvc.perform(post("/api/agents/" + id + "/offline")).andExpect(status().isOk());
        mvc.perform(get("/api/agents")).andExpect(status().isOk()).andExpect(jsonPath("$[0].name").value("renamed"));
    }

    @Test
    void cloneAgentEndpoint() throws Exception {
        String body = mvc.perform(post("/api/agents/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Base\",\"cliType\":\"CATDESK\",\"description\":\"d\","
                                + "\"capabilities\":\"[]\",\"messageContract\":\"{}\",\"systemPrompt\":\"p\","
                                + "\"cliCommand\":\"catdesk\",\"workingDirectory\":\"/tmp\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String id = body.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");

        mvc.perform(post("/api/agents/" + id + "/clone"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Base 副本"))
                .andExpect(jsonPath("$.status").value("DISCOVERED"))
                .andExpect(jsonPath("$.description").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.capabilities").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.systemPrompt").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.messageContract").value("{}"))
                .andExpect(jsonPath("$.cliCommand").value("catdesk"))
                .andExpect(jsonPath("$.workingDirectory").value("/tmp"));

        mvc.perform(post("/api/agents/" + id + "/clone")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Worker-2\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Worker-2"));

        mvc.perform(get("/api/agents"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));
    }

    @Test
    void discoverAndAdoptAndProtocolsEndpoints() throws Exception {
        String discovered = mvc.perform(get("/api/agents/discover"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertTrue(discovered.contains("\"command\":\"catdesk\""));
        boolean catdeskOnPath = false;
        for (String dir : discoveryService.searchDirectories()) {
            java.nio.file.Path candidate = java.nio.file.Path.of(dir).resolve("catdesk");
            if (java.nio.file.Files.isRegularFile(candidate) && java.nio.file.Files.isExecutable(candidate)) {
                catdeskOnPath = true;
            }
        }
        boolean catdeskDetected = false;
        for (com.fasterxml.jackson.databind.JsonNode node : new com.fasterxml.jackson.databind.ObjectMapper().readTree(discovered)) {
            if ("catdesk".equals(node.get("command").asText())) {
                catdeskDetected = node.get("detected").asBoolean();
            }
        }
        assertEquals(catdeskOnPath, catdeskDetected, "detected 必须与 PATH 中可执行文件的实际存在性一致");
        mvc.perform(post("/api/agents/adopt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"command\":\"catdesk\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workingDirectory").exists());
        mvc.perform(get("/api/cli/protocols"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.catdesk.sendArgs[1]").value("--dir"));
    }

    @Test
    void subscriptionEndpoints() throws Exception {
        data.agent("a-sub", AgentStatus.ONLINE);
        String body = mvc.perform(post("/api/subscriptions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"channelType\":\"wecom\",\"agentId\":\"a-sub\",\"taskTypes\":[\"RESEARCH\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.taskTypes").value("RESEARCH"))
                .andReturn().getResponse().getContentAsString();
        String id = body.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");

        mvc.perform(get("/api/subscriptions")).andExpect(status().isOk()).andExpect(jsonPath("$[0].agentId").value("a-sub"));
        mvc.perform(delete("/api/subscriptions/" + id)).andExpect(status().isOk());
        mvc.perform(get("/api/subscriptions")).andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void channelInboundEndpointCreatesTask() throws Exception {
        mvc.perform(post("/api/channels/wecom/inbound")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"externalId\":\"e1\",\"sender\":\"u1\",\"content\":\"do work\","
                                + "\"signature\":\"test-wecom-token\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("LINKED"))
                .andExpect(jsonPath("$.taskId").exists());
    }

    @Test
    void interventionEndpoints() throws Exception {
        data.task("ask-task", null, null, "GENERIC");
        data.agent("a-int", AgentStatus.ONLINE);

        mvc.perform(post("/api/tasks/ask-task/answer")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answer\":\"yes\",\"operator\":\"human\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TASK_NOT_BLOCKED"));

        Task blocked = taskRepository.findById("ask-task").orElseThrow();
        blocked.askQuestion("need info", java.time.Instant.parse("2026-01-01T00:00:00Z"));
        taskRepository.save(blocked);

        mvc.perform(post("/api/tasks/ask-task/answer")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answer\":\"yes\",\"operator\":\"human\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/tasks/ask-task/terminate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"stop\",\"operator\":\"human\"}"))
                .andExpect(status().isOk());

        mvc.perform(get("/api/tasks/ask-task"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("TERMINATED"));
    }

    @Test
    void domainExceptionMappedToConflictWithCode() throws Exception {
        mvc.perform(post("/api/subscriptions/nonexistent-id/unknown"))
                .andExpect(status().isNotFound());

        mvc.perform(post("/api/tasks/no-such-task/claim")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"agentId\":\"a1\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").exists())
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    void cliStatusResultAndMessagesEndpoints() throws Exception {
        mvc.perform(get("/api/cli/protocols")).andExpect(status().isOk());
        mvc.perform(post("/api/agents/no-such-agent/cli/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"hi\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("AGENT_NOT_FOUND"));
    }
}
