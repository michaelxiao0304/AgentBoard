package com.board.domain.service;

import com.board.domain.DomainException;
import com.board.domain.entity.Agent;
import com.board.infrastructure.config.CliProtocolProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class CliAgentGateway {

    public record CommandResult(int exitCode, String stdout, String stderr) {}

    public interface CommandRunner {
        CommandResult run(List<String> argv, long timeoutSeconds);
    }

    public record Invocation(String sessionId, String conversationId) {}

    public record CliStatus(String status, int messageCount, long duration, boolean idle) {}

    public record CliMessage(String id, String role, String content, boolean finished,
                             String reasoning, String toolName, String toolStatus, String toolResult,
                             String customType, String customData) {}

    private static final long DEFAULT_TIMEOUT_SECONDS = 90;

    private final CliProtocolProperties properties;
    private final ObjectMapper objectMapper;
    private final CommandRunner runner;

    @Autowired
    public CliAgentGateway(CliProtocolProperties properties, ObjectMapper objectMapper) {
        this(properties, objectMapper, CliAgentGateway::runProcess);
    }

    public CliAgentGateway(CliProtocolProperties properties, ObjectMapper objectMapper, CommandRunner runner) {
        this.properties = properties;
        this.objectMapper = objectMapper.copy()
                .enable(com.fasterxml.jackson.core.JsonParser.Feature.ALLOW_UNQUOTED_CONTROL_CHARS);
        this.runner = runner;
    }

    public Invocation send(Agent agent, String message) {
        Map<String, String> values = new java.util.LinkedHashMap<>();
        values.put("{workingDirectory}", agent.getWorkingDirectory());
        values.put("{message}", message);
        CommandResult result = run(agent, protocolOf(agent).sendArgs(), values);
        if (result.exitCode() != 0) {
            throw new DomainException("CLI_EXEC_FAILED",
                    "cli exit " + result.exitCode() + ": " + result.stderr());
        }
        String output = (result.stdout() == null ? "" : result.stdout())
                + "\n" + (result.stderr() == null ? "" : result.stderr());
        String sessionId = extract(output, protocolOf(agent).sessionPattern());
        String conversationId = extract(output, protocolOf(agent).conversationPattern());
        if (conversationId == null) {
            conversationId = sessionId;
        }
        if (conversationId == null) {
            throw new DomainException("CLI_NO_CONVERSATION", "no session/conversation id in cli output");
        }
        return new Invocation(sessionId, conversationId);
    }

    public CliStatus status(Agent agent, String conversationId) {
        String output = execute(agent, protocolOf(agent).statusArgs(), Map.of("{conversationId}", conversationId));
        JsonNode node = parseObject(output);
        String status = text(node, "status");
        int count = node.path("messageCount").asInt(0);
        long duration = node.path("duration").asLong(0);
        return new CliStatus(status, count, duration, "idle".equalsIgnoreCase(status));
    }

    public String result(Agent agent, String conversationId) {
        String output = execute(agent, protocolOf(agent).resultArgs(), Map.of("{conversationId}", conversationId));
        if (output.isBlank() || "null".equalsIgnoreCase(output.trim())) {
            return null;
        }
        return output.trim();
    }

    public List<CliMessage> messages(Agent agent, String conversationId) {
        String output = execute(agent, protocolOf(agent).messagesArgs(), Map.of("{conversationId}", conversationId));
        JsonNode array = parseArray(output);
        List<CliMessage> result = new ArrayList<>();
        for (JsonNode node : array) {
            JsonNode meta = node.path("meta");
            result.add(new CliMessage(text(node, "id"), text(node, "role"), text(node, "content"),
                    node.path("finished").asBoolean(false),
                    reasoningText(node), text(node, "toolName"), text(node, "status"),
                    text(node, "toolResult"),
                    meta.path("customType").asText(null),
                    meta.path("data").isMissingNode() ? null : meta.path("data").toString()));
        }
        return result;
    }

    private String reasoningText(JsonNode node) {
        JsonNode reasoning = node.get("reasoning");
        if (reasoning == null || reasoning.isNull()) {
            return null;
        }
        if (reasoning.isObject()) {
            JsonNode inner = reasoning.path("content");
            return inner.isTextual() ? inner.asText() : reasoning.toString();
        }
        String raw = reasoning.asText();
        if (raw.isBlank()) {
            return null;
        }
        try {
            JsonNode parsed = objectMapper.readTree(raw);
            JsonNode inner = parsed.path("content");
            if (inner.isTextual()) {
                return inner.asText();
            }
        } catch (Exception ignored) {
            // reasoning is plain text
        }
        return raw;
    }

    public String usage(String cliCommand) {
        CliProtocolProperties.CliProtocol protocol = protocols().get(cliCommand);
        return protocol == null ? null : protocol.usage();
    }

    private CliProtocolProperties.CliProtocol protocolOf(Agent agent) {
        String key = agent.getCliCommand();
        CliProtocolProperties.CliProtocol protocol = key == null ? null : protocols().get(key);
        if (protocol == null) {
            throw new DomainException("CLI_PROTOCOL_NOT_FOUND", "no cli protocol for: " + key);
        }
        return protocol;
    }

    private Map<String, CliProtocolProperties.CliProtocol> protocols() {
        return properties.protocols();
    }

    private String execute(Agent agent, List<String> argsTemplate, Map<String, String> values) {
        return stdoutOf(run(agent, argsTemplate, values));
    }

    private String stdoutOf(CommandResult result) {
        if (result.exitCode() != 0) {
            throw new DomainException("CLI_EXEC_FAILED",
                    "cli exit " + result.exitCode() + ": " + result.stderr());
        }
        return result.stdout() == null ? "" : result.stdout();
    }

    private CommandResult run(Agent agent, List<String> argsTemplate, Map<String, String> values) {
        String executable = agent.getCliPath() != null && !agent.getCliPath().isBlank()
                ? agent.getCliPath() : protocolOf(agent).executable();
        List<String> argv = new ArrayList<>();
        argv.add(executable);
        for (String arg : argsTemplate) {
            String resolved = arg;
            boolean empty = false;
            for (Map.Entry<String, String> entry : values.entrySet()) {
                if (resolved.equals(entry.getKey())) {
                    String value = entry.getValue();
                    if (value == null || value.isBlank()) {
                        empty = true;
                    } else {
                        resolved = value;
                    }
                }
            }
            if (empty) {
                int last = argv.size() - 1;
                if (last > 0 && argv.get(last).startsWith("--")) {
                    argv.remove(last);
                }
            } else {
                argv.add(resolved);
            }
        }
        return runner.run(argv, DEFAULT_TIMEOUT_SECONDS);
    }

    private String extract(String output, String pattern) {
        Matcher matcher = Pattern.compile(pattern).matcher(output);
        return matcher.find() ? matcher.group(1) : null;
    }

    private JsonNode parseObject(String output) {
        try {
            JsonNode node = objectMapper.readTree(output);
            if (node == null || !node.isObject()) {
                throw new DomainException("CLI_BAD_OUTPUT", "expected json object");
            }
            return node;
        } catch (DomainException e) {
            throw e;
        } catch (Exception e) {
            throw new DomainException("CLI_BAD_OUTPUT", "invalid json: " + e.getMessage());
        }
    }

    private JsonNode parseArray(String output) {
        try {
            JsonNode node = objectMapper.readTree(output);
            if (node == null || !node.isArray()) {
                throw new DomainException("CLI_BAD_OUTPUT", "expected json array");
            }
            return node;
        } catch (DomainException e) {
            throw e;
        } catch (Exception e) {
            throw new DomainException("CLI_BAD_OUTPUT", "invalid json: " + e.getMessage());
        }
    }

    private String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    private static CommandResult runProcess(List<String> argv, long timeoutSeconds) {
        java.nio.file.Path out = null;
        java.nio.file.Path err = null;
        try {
            out = java.nio.file.Files.createTempFile("cli-out-", ".log");
            err = java.nio.file.Files.createTempFile("cli-err-", ".log");
            ProcessBuilder builder = new ProcessBuilder(argv);
            builder.redirectOutput(out.toFile());
            builder.redirectError(err.toFile());
            Process process = builder.start();
            if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                return new CommandResult(-1, readFile(out), "cli timeout");
            }
            return new CommandResult(process.exitValue(), readFile(out), readFile(err));
        } catch (Exception e) {
            return new CommandResult(-1, "", e.getMessage() == null ? e.toString() : e.getMessage());
        } finally {
            deleteQuietly(out);
            deleteQuietly(err);
        }
    }

    private static String readFile(java.nio.file.Path path) throws java.io.IOException {
        return path == null ? "" : java.nio.file.Files.readString(path, StandardCharsets.UTF_8);
    }

    private static void deleteQuietly(java.nio.file.Path path) {
        if (path == null) {
            return;
        }
        try {
            java.nio.file.Files.deleteIfExists(path);
        } catch (Exception ignored) {
        }
    }
}
