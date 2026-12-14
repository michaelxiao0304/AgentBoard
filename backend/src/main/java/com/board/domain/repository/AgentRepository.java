package com.board.domain.repository;

import com.board.domain.entity.Agent;
import com.board.domain.enums.AgentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface AgentRepository extends JpaRepository<Agent, String> {

    List<Agent> findByStatus(AgentStatus status);

    Optional<Agent> findByCliCommand(String cliCommand);

    Optional<Agent> findFirstByCliCommand(String cliCommand);
}
