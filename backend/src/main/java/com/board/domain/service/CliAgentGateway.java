package com.board.domain.service;

import com.board.domain.DomainException;
import com.board.domain.entity.Agent;
import com.board.infrastructure.config.CliProtocolProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.InputStreamReader;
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

    public record CliMessage(String id, String role, String content, boolean finished) {}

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
        this.objectMapper = objectMapper;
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
            result.add(new CliMessage(text(node, "id"), text(node, "role"),
                    text(node, "content"), node.path("finished").asBoolean(false)));
        }
        return result;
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
        try {
            ProcessBuilder builder = new ProcessBuilder(argv);
            builder.redirectErrorStream(false);
            Process process = builder.start();
            String stdout = readAll(process.getInputStream());
            String stderr = readAll(process.getErrorStream());
            if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                return new CommandResult(-1, stdout, "cli timeout");
            }
            return new CommandResult(process.exitValue(), stdout, stderr);
        } catch (Exception e) {
            return new CommandResult(-1, "", e.getMessage() == null ? e.toString() : e.getMessage());
        }
    }

    private static String readAll(java.io.InputStream stream) throws java.io.IOException {
        StringBuilder out = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                out.append(line).append('\n');
            }
        }
        return out.toString();
    }
}
