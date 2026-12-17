package com.board.api;

import com.board.domain.enums.TaskStatus;
import java.time.Instant;

public record TaskSummary(String id, String title, String taskType, String parentTaskId,
                          TaskStatus status, String ownerAgentId, String question,
                          Instant createdAt, Instant updatedAt) {
}
