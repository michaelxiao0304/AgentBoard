package com.board.domain.service;

import com.board.domain.DomainException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
public class FollowUpCodec {

    private final ObjectMapper objectMapper;

    public FollowUpCodec(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public Optional<FollowUpSpec> parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        JsonNode node;
        try {
            node = objectMapper.readTree(raw);
        } catch (Exception e) {
            throw new DomainException("FOLLOW_UP_INVALID", "follow up must be valid JSON");
        }
        if (!node.isObject()) {
            throw new DomainException("FOLLOW_UP_INVALID", "follow up must be a JSON object");
        }
        String taskType = text(node, "taskType");
        if (taskType == null) {
            throw new DomainException("FOLLOW_UP_INVALID", "follow up taskType is required");
        }
        return Optional.of(new FollowUpSpec(taskType.toUpperCase(),
                text(node, "title"), text(node, "payload")));
    }

    public String normalize(String raw) {
        Optional<FollowUpSpec> spec = parse(raw);
        if (spec.isEmpty()) {
            return null;
        }
        FollowUpSpec value = spec.get();
        ObjectNode node = objectMapper.createObjectNode();
        node.put("taskType", value.taskType());
        if (value.title() != null) {
            node.put("title", value.title());
        }
        if (value.payload() != null) {
            node.put("payload", value.payload());
        }
        return node.toString();
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull() || !value.isTextual()) {
            return null;
        }
        String text = value.asText().trim();
        return text.isEmpty() ? null : text;
    }
}
