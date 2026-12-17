package com.board.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "board.worker")
public class WorkerProperties {

    private boolean autoStart = true;
    private String nodeCommand = "node";
    private String script = "../tools/agent-worker.mjs";
    private String baseUrl = "http://localhost:8080";
    private String logDir = "../.workbuddy/logs";
    private long pollMs = 4000;

    public boolean isAutoStart() {
        return autoStart;
    }

    public void setAutoStart(boolean autoStart) {
        this.autoStart = autoStart;
    }

    public String getNodeCommand() {
        return nodeCommand;
    }

    public void setNodeCommand(String nodeCommand) {
        this.nodeCommand = nodeCommand;
    }

    public String getScript() {
        return script;
    }

    public void setScript(String script) {
        this.script = script;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public String getLogDir() {
        return logDir;
    }

    public void setLogDir(String logDir) {
        this.logDir = logDir;
    }

    public long getPollMs() {
        return pollMs;
    }

    public void setPollMs(long pollMs) {
        this.pollMs = pollMs;
    }
}
