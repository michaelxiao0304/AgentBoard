package com.board.infrastructure.worker;

import com.board.domain.entity.Agent;
import com.board.domain.service.AgentService;
import com.board.infrastructure.config.WorkerProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class WorkerBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(WorkerBootstrap.class);

    private final AgentService agentService;
    private final WorkerProcessManager workerProcessManager;
    private final WorkerProperties properties;

    public WorkerBootstrap(AgentService agentService, WorkerProcessManager workerProcessManager,
                           WorkerProperties properties) {
        this.agentService = agentService;
        this.workerProcessManager = workerProcessManager;
        this.properties = properties;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!properties.isAutoStart()) {
            return;
        }
        List<Agent> active = agentService.resumeActive();
        int started = 0;
        for (Agent agent : active) {
            if (workerProcessManager.start(agent.getId(), agent.getName())) {
                started++;
            }
        }
        log.info("worker bootstrap: {} active agent(s), {} worker(s) started", active.size(), started);
    }
}
