package com.board;

import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class DatabaseCleaner {

    private final EntityManager entityManager;

    public DatabaseCleaner(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Transactional
    public void clean() {
        entityManager.createNativeQuery("DELETE FROM task_result").executeUpdate();
        entityManager.createNativeQuery("DELETE FROM audit_log").executeUpdate();
        entityManager.createNativeQuery("DELETE FROM channel_message").executeUpdate();
        entityManager.createNativeQuery("DELETE FROM channel_subscription").executeUpdate();
        entityManager.createNativeQuery("UPDATE task SET parent_task_id = NULL").executeUpdate();
        entityManager.createNativeQuery("DELETE FROM task").executeUpdate();
        entityManager.createNativeQuery("DELETE FROM agent").executeUpdate();
        entityManager.createNativeQuery("DELETE FROM capability_tag").executeUpdate();
    }
}
