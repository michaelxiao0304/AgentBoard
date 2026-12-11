package com.board.domain.service;

import com.board.domain.entity.Agent;
import com.board.domain.enums.AgentStatus;
import com.board.domain.repository.AgentRepository;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

@Service
public class AgentDiscoveryService {

    public record KnownCli(String command, String displayName, String cliType,
                           String description, String defaultCapabilities, String defaultSystemPrompt,
                           String defaultWorkingDirectory) {}

    public record DiscoveredAgent(String command, String displayName, String cliType,
                                  String description, String defaultCapabilities, String defaultSystemPrompt,
                                  String defaultWorkingDirectory,
                                  boolean detected, String path, String version,
                                  boolean registered, String agentId) {}

    private static final String HOME = System.getProperty("user.home");
    private static final String CATDESK_WORKSPACE = HOME + "/.catpaw/desk_default_workspace";

    private static final List<KnownCli> KNOWN = List.of(
            new KnownCli("claude", "Claude Code", "CLAUDE_CODE",
                    "Anthropic 官方命令行编程助手",
                    "[\"CODING\",\"RESEARCH\",\"WRITING\"]",
                    "你是 Claude Code 命令行智能体。领取任务后按结果契约输出结构化 JSON，并在不确定时向人类提问。", HOME),
            new KnownCli("codex", "OpenAI Codex", "CODEX",
                    "OpenAI 官方命令行编程助手",
                    "[\"CODING\",\"REVIEW\"]",
                    "你是 Codex 命令行智能体。领取任务后按结果契约输出结构化 JSON，禁止修改契约外的字段。", HOME),
            new KnownCli("agy", "Antigravity", "ANTIGRAVITY",
                    "Antigravity 命令行智能体",
                    "[\"CODING\",\"RESEARCH\"]",
                    "你是 Antigravity 命令行智能体。领取任务后按结果契约输出结构化 JSON。", HOME),
            new KnownCli("zcode", "Zcode", "ZCODE",
                    "Zcode 命令行智能体",
                    "[\"CODING\",\"REVIEW\"]",
                    "你是 Zcode 命令行智能体。领取任务后按结果契约输出结构化 JSON。", HOME),
            new KnownCli("gemini", "Gemini CLI", "GEMINI",
                    "Google Gemini 命令行智能体",
                    "[\"RESEARCH\",\"WRITING\",\"CODING\"]",
                    "你是 Gemini 命令行智能体。领取任务后按结果契约输出结构化 JSON。", HOME),
            new KnownCli("cursor-agent", "Cursor Agent", "CURSOR",
                    "Cursor 命令行智能体",
                    "[\"CODING\",\"REVIEW\"]",
                    "你是 Cursor 命令行智能体。领取任务后按结果契约输出结构化 JSON。", HOME),
            new KnownCli("catdesk", "CatDesk", "CATDESK",
                    "CatPaw Desk 命令行智能体",
                    "[\"CODING\",\"REVIEW\"]",
                    "你是 CatDesk 命令行智能体。领取任务后按结果契约输出结构化 JSON。", CATDESK_WORKSPACE)
    );

    private final AgentRepository agentRepository;
    private final AgentService agentService;

    public AgentDiscoveryService(AgentRepository agentRepository, AgentService agentService) {
        this.agentRepository = agentRepository;
        this.agentService = agentService;
    }

    public List<DiscoveredAgent> discover() {
        Map<String, String> pathIndex = executableIndex();
        Map<String, Agent> registeredByCommand = new LinkedHashMap<>();
        for (Agent agent : agentRepository.findAll()) {
            if (agent.getCliCommand() != null && !agent.getCliCommand().isBlank()) {
                registeredByCommand.putIfAbsent(agent.getCliCommand(), agent);
            }
        }

        List<DiscoveredAgent> result = new ArrayList<>();
        for (KnownCli known : KNOWN) {
            String exePath = pathIndex.get(known.command());
            boolean detected = exePath != null;
            String version = detected ? probeVersion(exePath) : null;
            Agent existing = registeredByCommand.get(known.command());
            if (detected && existing == null) {
                existing = agentService.adopt(known.command(), known.displayName(), known.cliType(),
                        known.description(), known.defaultCapabilities(), known.defaultSystemPrompt(),
                        exePath, known.defaultWorkingDirectory());
                registeredByCommand.put(known.command(), existing);
            } else if (detected) {
                agentService.backfillCliPath(known.command(), exePath);
                agentService.backfillWorkingDirectory(known.command(), known.defaultWorkingDirectory());
            }
            result.add(new DiscoveredAgent(
                    known.command(), known.displayName(), known.cliType(),
                    known.description(), known.defaultCapabilities(), known.defaultSystemPrompt(),
                    known.defaultWorkingDirectory(),
                    detected, exePath, version,
                    existing != null, existing != null ? existing.getId() : null));
        }
        result.sort(Comparator.comparing(DiscoveredAgent::detected).reversed()
                .thenComparing(DiscoveredAgent::displayName));
        return result;
    }

    public Optional<KnownCli> known(String command) {
        return KNOWN.stream().filter(k -> k.command().equals(command)).findFirst();
    }

    private Map<String, String> executableIndex() {
        Map<String, String> index = new LinkedHashMap<>();
        String pathVar = System.getenv("PATH");
        if (pathVar == null || pathVar.isBlank()) {
            return index;
        }
        for (String dir : Arrays.asList(pathVar.split(java.io.File.pathSeparator))) {
            if (dir.isBlank()) {
                continue;
            }
            Path dirPath = Path.of(dir);
            if (!Files.isDirectory(dirPath)) {
                continue;
            }
            for (KnownCli known : KNOWN) {
                if (index.containsKey(known.command())) {
                    continue;
                }
                Path candidate = dirPath.resolve(known.command());
                if (Files.isRegularFile(candidate) && Files.isExecutable(candidate)) {
                    index.put(known.command(), candidate.toAbsolutePath().toString());
                }
            }
        }
        return index;
    }

    private String probeVersion(String exePath) {
        try {
            ProcessBuilder builder = new ProcessBuilder(exePath, "--version");
            builder.redirectErrorStream(true);
            Process process = builder.start();
            StringBuilder out = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null && out.length() < 512) {
                    out.append(line).append('\n');
                }
            }
            if (!process.waitFor(4, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                return null;
            }
            String first = Arrays.stream(out.toString().split("\\R"))
                    .map(String::trim)
                    .filter(s -> !s.isBlank())
                    .findFirst()
                    .orElse(null);
            if (first == null || first.toLowerCase().contains("error")) {
                return null;
            }
            return first.length() > 80 ? first.substring(0, 80) : first;
        } catch (Exception e) {
            return null;
        }
    }
}
