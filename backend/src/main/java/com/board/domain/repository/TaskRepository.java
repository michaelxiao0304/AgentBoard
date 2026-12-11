package com.board.domain.repository;

import com.board.domain.entity.Task;
import com.board.domain.enums.TaskStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.util.List;

public interface TaskRepository extends JpaRepository<Task, String> {

    List<Task> findByStatus(TaskStatus status);

    List<Task> findByParentTaskId(String parentTaskId);

    @Modifying
    @Query("""
        update Task t set t.status = :claimed,
            t.ownerAgentId = :agentId, t.claimToken = :token,
            t.leaseExpiresAt = :expiry, t.heartbeatAt = :now, t.updatedAt = :now
        where t.id = :id and t.status = :pending
        """)
    int claimPending(@Param("id") String id, @Param("agentId") String agentId,
                     @Param("token") String token, @Param("expiry") Instant expiry,
                     @Param("now") Instant now, @Param("claimed") TaskStatus claimed,
                     @Param("pending") TaskStatus pending);

    @Modifying
    @Query("""
        update Task t set t.leaseExpiresAt = :expiry, t.heartbeatAt = :now, t.updatedAt = :now
        where t.id = :id and t.ownerAgentId = :agentId and t.claimToken = :token
          and t.status in :activeStates
        """)
    int renewLease(@Param("id") String id, @Param("agentId") String agentId,
                   @Param("token") String token, @Param("expiry") Instant expiry,
                   @Param("now") Instant now, @Param("activeStates") List<TaskStatus> activeStates);

    @Modifying
    @Query("""
        update Task t set t.status = :pending,
            t.ownerAgentId = null, t.claimToken = null, t.leaseExpiresAt = null,
            t.heartbeatAt = null, t.updatedAt = :now
        where t.id = :id and t.claimToken = :token
          and t.status in :activeStates
        """)
    int requeueExpired(@Param("id") String id, @Param("token") String token, @Param("now") Instant now,
                       @Param("pending") TaskStatus pending,
                       @Param("activeStates") List<TaskStatus> activeStates);

    @Query("""
        select t.id from Task t where t.status in :activeStates and t.leaseExpiresAt < :now
        """)
    List<String> findExpiredLeaseIds(@Param("now") Instant now,
                                     @Param("activeStates") List<TaskStatus> activeStates);

    @Modifying
    @Query("""
        update Task t set t.status = :running, t.updatedAt = :now
        where t.id = :id and t.ownerAgentId = :agentId and t.claimToken = :token
          and t.status = :claimed
        """)
    int markRunning(@Param("id") String id, @Param("agentId") String agentId,
                    @Param("token") String token, @Param("now") Instant now,
                    @Param("running") TaskStatus running, @Param("claimed") TaskStatus claimed);
}
