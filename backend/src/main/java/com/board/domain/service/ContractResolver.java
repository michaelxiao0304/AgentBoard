package com.board.domain.service;

import com.board.domain.entity.Agent;
import com.board.domain.entity.Task;
import com.board.domain.repository.AgentRepository;
import org.springframework.stereotype.Component;

@Component
public class ContractResolver {

    public static final String SOURCE_TASK = "TASK";
    public static final String SOURCE_AGENT_TYPE = "AGENT_TYPE";
    public static final String SOURCE_AGENT = "AGENT";
    public static final String SOURCE_NONE = "NONE";

    public record Resolved(String source, String schema) {
    }

    private final AgentRepository agentRepository;
    private final TypeContractCodec typeContractCodec;

    public ContractResolver(AgentRepository agentRepository, TypeContractCodec typeContractCodec) {
        this.agentRepository = agentRepository;
        this.typeContractCodec = typeContractCodec;
    }

    public Resolved resolve(Task task) {
        if (hasText(task.getResultSchema())) {
            return new Resolved(SOURCE_TASK, task.getResultSchema());
        }
        if (task.getOwnerAgentId() != null) {
            Agent agent = agentRepository.findById(task.getOwnerAgentId()).orElse(null);
            if (agent != null) {
                String byType = typeContractCodec.lookup(agent.getTypeContracts(), task.getTaskType());
                if (hasText(byType)) {
                    return new Resolved(SOURCE_AGENT_TYPE, byType);
                }
                if (hasText(agent.getMessageContract())) {
                    return new Resolved(SOURCE_AGENT, agent.getMessageContract());
                }
            }
        }
        return new Resolved(SOURCE_NONE, null);
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
