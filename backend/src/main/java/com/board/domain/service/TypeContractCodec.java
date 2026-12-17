package com.board.domain.service;

import com.board.domain.DomainException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Component;

import java.util.Iterator;
import java.util.Map;

@Component
public class TypeContractCodec {

    private final ObjectMapper objectMapper;

    public TypeContractCodec(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public String normalize(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        JsonNode node;
        try {
            node = objectMapper.readTree(raw);
        } catch (Exception e) {
            throw new DomainException("AGENT_CONTRACT_INVALID", "type contracts must be valid JSON");
        }
        if (!node.isObject()) {
            throw new DomainException("AGENT_CONTRACT_INVALID", "type contracts must be a JSON object");
        }
        ObjectNode normalized = objectMapper.createObjectNode();
        Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> entry = fields.next();
            String key = entry.getKey() == null ? "" : entry.getKey().trim().toUpperCase();
            if (key.isEmpty()) {
                throw new DomainException("AGENT_CONTRACT_INVALID", "task type key must not be blank");
            }
            JsonNode value = entry.getValue();
            String schema = schemaText(value);
            if (schema == null) {
                throw new DomainException("AGENT_CONTRACT_INVALID",
                        "contract for " + key + " must be a JSON Schema object or string");
            }
            normalized.put(key, schema);
        }
        return normalized.isEmpty() ? null : normalized.toString();
    }

    private static String schemaText(JsonNode value) {
        if (value == null) {
            return null;
        }
        if (value.isTextual()) {
            String text = value.asText().trim();
            return text.isEmpty() ? null : text;
        }
        if (value.isObject()) {
            return value.toString();
        }
        return null;
    }

    public String lookup(String typeContracts, String taskType) {
        if (typeContracts == null || typeContracts.isBlank()
                || taskType == null || taskType.isBlank()) {
            return null;
        }
        String wanted = taskType.trim().toUpperCase();
        try {
            JsonNode node = objectMapper.readTree(typeContracts);
            Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> entry = fields.next();
                if (entry.getKey() != null && entry.getKey().trim().toUpperCase().equals(wanted)) {
                    return schemaText(entry.getValue());
                }
            }
            return null;
        } catch (Exception e) {
            return null;
        }
    }
}
