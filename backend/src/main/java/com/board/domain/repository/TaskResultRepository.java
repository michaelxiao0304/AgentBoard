package com.board.domain.repository;

import com.board.domain.entity.TaskResult;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface TaskResultRepository extends JpaRepository<TaskResult, String> {

    List<TaskResult> findByTaskId(String taskId);
}
