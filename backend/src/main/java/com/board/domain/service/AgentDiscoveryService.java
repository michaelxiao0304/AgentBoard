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
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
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

    private static final long VERSION_CACHE_SECONDS = 60;
    private static final long PROBE_TIMEOUT_SECONDS = 4;

    private final AgentRepository agentRepository;
    private final AgentService agentService;
    private final Clock clock;
    private static final long SEARCH_CACHE_SECONDS = 60;
    private static final long LOGIN_SHELL_TIMEOUT_SECONDS = 3;

    private final Map<String, CachedVersion> versionCache = new ConcurrentHashMap<>();
    private final Object adoptionLock = new Object();
    private volatile CachedSearch cachedSearch;

    private record CachedSearch(List<String> directories, Instant at) {
    }

    public AgentDiscoveryService(AgentRepository agentRepository, AgentService agentService, Clock clock) {
        this.agentRepository = agentRepository;
        this.agentService = agentService;
        this.clock = clock;
    }

    public List<DiscoveredAgent> discover() {
        Map<String, String> pathIndex = executableIndex();
        Map<String, String> versions = probeVersions(pathIndex);
        List<DiscoveredAgent> result = new ArrayList<>();
        synchronized (adoptionLock) {
        Map<String, Agent> registeredByCommand = new LinkedHashMap<>();
        for (Agent agent : agentRepository.findAll()) {
            if (agent.getCliCommand() != null && !agent.getCliCommand().isBlank()) {
                registeredByCommand.putIfAbsent(agent.getCliCommand(), agent);
            }
        }
        for (KnownCli known : KNOWN) {
            String exePath = pathIndex.get(known.command());
            boolean detected = exePath != null;
            String version = detected ? versions.get(known.command()) : null;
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
        }
        result.sort(Comparator.comparing(DiscoveredAgent::detected).reversed()
                .thenComparing(DiscoveredAgent::displayName));
        return result;
    }

    public Optional<KnownCli> known(String command) {
        return KNOWN.stream().filter(k -> k.command().equals(command)).findFirst();
    }

    Map<String, String> executableIndex() {
        Map<String, String> index = new LinkedHashMap<>();
        for (String dir : searchDirectories()) {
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

    public List<String> searchDirectories() {
        CachedSearch cached = cachedSearch;
        if (cached != null && cached.at.plusSeconds(SEARCH_CACHE_SECONDS).isAfter(clock.instant())) {
            return cached.directories;
        }
        LinkedHashSet<String> directories = new LinkedHashSet<>();
        directories.addAll(splitPath(System.getenv("PATH")));
        directories.addAll(splitPath(loginShellPath()));
        directories.addAll(commonInstallDirectories());
        List<String> result = new ArrayList<>(directories);
        cachedSearch = new CachedSearch(result, clock.instant());
        return result;
    }

    private List<String> splitPath(String pathVar) {
        List<String> directories = new ArrayList<>();
        if (pathVar == null || pathVar.isBlank()) {
            return directories;
        }
        for (String dir : Arrays.asList(pathVar.split(java.io.File.pathSeparator))) {
            if (!dir.isBlank()) {
                directories.add(dir);
            }
        }
        return directories;
    }

    private String loginShellPath() {
        for (String[] command : new String[][]{{"/bin/zsh", "-l", "-c", "echo $PATH"}, {"/bin/bash", "-l", "-c", "echo $PATH"}}) {
            try {
                Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
                if (!process.waitFor(LOGIN_SHELL_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                    process.destroyForcibly();
                    continue;
                }
                if (process.exitValue() != 0) {
                    continue;
                }
                String output;
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                    output = reader.readLine();
                }
                if (output != null && !output.isBlank()) {
                    return output.trim();
                }
            } catch (java.io.IOException e) {
                continue;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return "";
            }
        }
        return "";
    }

    private List<String> commonInstallDirectories() {
        List<String> directories = new ArrayList<>();
        directories.add(HOME + "/.catdesk/bin");
        directories.add(HOME + "/.catpaw/bin");
        directories.add(HOME + "/.local/bin");
        directories.add(HOME + "/bin");
        try (java.util.stream.Stream<Path> apps = Files.list(Path.of("/Applications"))) {
            apps.filter(Files::isDirectory)
                    .filter(path -> path.getFileName().toString().endsWith(".app"))
                    .forEach(app -> directories.add(app.resolve("Contents/Resources/bin").toString()));
        } catch (java.io.IOException e) {
            return directories;
        }
        return directories;
    }

    private Map<String, String> probeVersions(Map<String, String> pathIndex) {
        if (pathIndex.isEmpty()) {
            return Map.of();
        }
        Map<String, String> versions = new ConcurrentHashMap<>();
        ExecutorService pool = Executors.newFixedThreadPool(Math.min(pathIndex.size(), 8));
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (Map.Entry<String, String> entry : pathIndex.entrySet()) {
                futures.add(pool.submit(() -> {
                    String version = cachedVersion(entry.getValue());
                    if (version != null) {
                        versions.put(entry.getKey(), version);
                    }
                }));
            }
            for (Future<?> future : futures) {
                future.get(PROBE_TIMEOUT_SECONDS * 2, TimeUnit.SECONDS);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            return versions;
        } finally {
            pool.shutdownNow();
        }
        return versions;
    }

    private String cachedVersion(String exePath) {
        CachedVersion cached = versionCache.get(exePath);
        if (cached != null && cached.at.plusSeconds(VERSION_CACHE_SECONDS).isAfter(clock.instant())) {
            return cached.version;
        }
        String version = probeVersion(exePath);
        versionCache.put(exePath, new CachedVersion(version, clock.instant()));
        return version;
    }

    private record CachedVersion(String version, Instant at) {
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
