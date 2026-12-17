package com.board.infrastructure.worker;

import com.board.infrastructure.config.WorkerProperties;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class WorkerProcessManager {

    private static final Logger log = LoggerFactory.getLogger(WorkerProcessManager.class);

    private final WorkerProperties properties;
    private final Map<String, Process> processes = new ConcurrentHashMap<>();

    public WorkerProcessManager(WorkerProperties properties) {
        this.properties = properties;
    }

    public synchronized boolean start(String agentId, String agentName) {
        if (!properties.isAutoStart()) {
            return false;
        }
        Process existing = processes.get(agentId);
        if (existing != null && existing.isAlive()) {
            return false;
        }
        processes.remove(agentId);

        Path script = Paths.get(properties.getScript()).toAbsolutePath().normalize();
        if (!Files.exists(script)) {
            log.warn("worker script not found, skip auto start: {}", script);
            return false;
        }

        try {
            Path logDir = Paths.get(properties.getLogDir()).toAbsolutePath().normalize();
            Files.createDirectories(logDir);
            Path logFile = logDir.resolve("worker-" + agentId + ".log");

            List<String> argv = List.of(
                    properties.getNodeCommand(),
                    script.toString(),
                    "--agent", agentId,
                    "--base", properties.getBaseUrl(),
                    "--poll", String.valueOf(properties.getPollMs()));

            ProcessBuilder builder = new ProcessBuilder(argv);
            builder.redirectOutput(ProcessBuilder.Redirect.appendTo(logFile.toFile()));
            builder.redirectError(ProcessBuilder.Redirect.appendTo(logFile.toFile()));
            Process process = builder.start();
            processes.put(agentId, process);
            log.info("worker started for agent {} ({}), pid {}", agentName, agentId, process.pid());
            return true;
        } catch (IOException e) {
            log.warn("failed to start worker for agent {}: {}", agentId, e.getMessage());
            return false;
        }
    }

    public synchronized boolean stop(String agentId) {
        Process process = processes.remove(agentId);
        if (process == null) {
            return false;
        }
        process.destroy();
        try {
            if (!process.waitFor(5, java.util.concurrent.TimeUnit.SECONDS)) {
                process.destroyForcibly();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
        }
        return true;
    }

    public boolean isRunning(String agentId) {
        Process process = processes.get(agentId);
        return process != null && process.isAlive();
    }

    @PreDestroy
    public synchronized void stopAll() {
        for (String agentId : List.copyOf(processes.keySet())) {
            stop(agentId);
        }
    }
}
