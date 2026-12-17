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

    @Query("""
        select new com.board.api.TaskSummary(t.id, t.title, t.taskType, t.parentTaskId,
            t.status, t.ownerAgentId, t.question, t.createdAt, t.updatedAt)
        from Task t
        """)
    List<com.board.api.TaskSummary> findSummaries();

    @Query("""
        select new com.board.api.TaskSummary(t.id, t.title, t.taskType, t.parentTaskId,
            t.status, t.ownerAgentId, t.question, t.createdAt, t.updatedAt)
        from Task t where t.id in :ids
        """)
    List<com.board.api.TaskSummary> findSummariesByIdIn(@Param("ids") List<String> ids);

    List<Task> findByParentTaskId(String parentTaskId);

    @Query(value = """
        WITH RECURSIVE anc(id, parent_task_id, depth) AS (
            SELECT id, parent_task_id, 0 FROM task WHERE id = :id
            UNION ALL
            SELECT t.id, t.parent_task_id, anc.depth + 1
            FROM task t JOIN anc ON t.id = anc.parent_task_id
            WHERE anc.depth < 5000
        )
        SELECT id FROM anc WHERE id <> :id ORDER BY depth ASC
        """, nativeQuery = true)
    List<String> findAncestorIds(@Param("id") String id);

    @Query(value = """
        WITH RECURSIVE sub(id, depth) AS (
            SELECT id, 0 FROM task WHERE parent_task_id = :id
            UNION ALL
            SELECT t.id, sub.depth + 1
            FROM task t JOIN sub ON t.parent_task_id = sub.id
            WHERE sub.depth < 5000
        )
        SELECT id FROM sub
        """, nativeQuery = true)
    List<String> findDescendantIds(@Param("id") String id);

    @Query(value = """
        WITH RECURSIVE anc(id, parent_task_id, depth) AS (
            SELECT id, parent_task_id, 0 FROM task WHERE id = :id
            UNION ALL
            SELECT t.id, t.parent_task_id, anc.depth + 1
            FROM task t JOIN anc ON t.id = anc.parent_task_id
            WHERE anc.depth < 5000
        )
        SELECT COUNT(*) FROM anc WHERE id = :target
        """, nativeQuery = true)
    long countAncestorMatches(@Param("id") String id, @Param("target") String target);

    @Query("""
        select count(t) from Task t
        where t.ownerAgentId = :agentId and t.status in :statuses
        """)
    long countInFlightByOwnerAgentId(@Param("agentId") String agentId,
                                      @Param("statuses") List<com.board.domain.enums.TaskStatus> statuses);


    @Query("""
        select t from Task t where t.id in :ids
        """)
    List<Task> findAllByIdIn(@Param("ids") List<String> ids);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        update Task t set t.parentTaskId = null where t.id in :ids
        """)
    int detachParents(@Param("ids") List<String> ids);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        delete from Task t where t.id in :ids
        """)
    int deleteAllByIdIn(@Param("ids") List<String> ids);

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
            t.heartbeatAt = null, t.sessionId = null, t.conversationId = null, t.updatedAt = :now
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
