package com.board.domain.repository;

import com.board.domain.entity.AuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface AuditLogRepository extends JpaRepository<AuditLog, String> {

    List<AuditLog> findByTaskIdOrderByCreatedAtAsc(String taskId);
}
