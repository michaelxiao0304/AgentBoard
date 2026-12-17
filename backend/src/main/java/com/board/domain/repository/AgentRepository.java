package com.board.domain.repository;

import com.board.domain.entity.Agent;
import com.board.domain.enums.AgentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface AgentRepository extends JpaRepository<Agent, String> {

    List<Agent> findByStatus(AgentStatus status);

    List<Agent> findByStatusIn(List<AgentStatus> statuses);

    Optional<Agent> findByCliCommand(String cliCommand);

    Optional<Agent> findFirstByCliCommand(String cliCommand);

    @Query("""
        select a from Agent a
        where a.status in :statuses
          and (a.lastSeenAt is null or a.lastSeenAt < :cutoff)
        """)
    List<Agent> findStale(@Param("statuses") List<AgentStatus> statuses,
                          @Param("cutoff") Instant cutoff);
}
