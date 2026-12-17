package com.board.domain.repository;

import com.board.domain.entity.TaskResult;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface TaskResultRepository extends JpaRepository<TaskResult, String> {

    List<TaskResult> findByTaskId(String taskId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        delete from TaskResult r where r.taskId in :taskIds
        """)
    int deleteByTaskIdIn(@Param("taskIds") List<String> taskIds);
}
