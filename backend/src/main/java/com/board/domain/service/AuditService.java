package com.board.domain.service;

import com.board.domain.entity.AuditLog;
import com.board.domain.repository.AuditLogRepository;
import com.board.infrastructure.config.IdGenerator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.time.Clock;
import java.time.Instant;

@Service
public class AuditService {

    private final AuditLogRepository auditLogRepository;
    private final IdGenerator idGenerator;
    private final Clock clock;

    public AuditService(AuditLogRepository auditLogRepository, IdGenerator idGenerator, Clock clock) {
        this.auditLogRepository = auditLogRepository;
        this.idGenerator = idGenerator;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(String taskId, String agentId, String action, String actor, String detail) {
        Instant now = clock.instant();
        AuditLog log = new AuditLog(idGenerator.next(), taskId, agentId, action, actor, detail, now);
        auditLogRepository.save(log);
    }
}
