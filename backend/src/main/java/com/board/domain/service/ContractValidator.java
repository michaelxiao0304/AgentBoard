package com.board.domain.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SpecVersion;
import com.networknt.schema.ValidationMessage;
import org.springframework.stereotype.Component;
import java.util.List;
import java.util.Set;

@Component
public class ContractValidator {

    private final ObjectMapper objectMapper;
    private final JsonSchemaFactory schemaFactory;

    public ContractValidator(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.schemaFactory = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012);
    }

    public List<String> validate(String schemaJson, String payloadJson) {
        try {
            JsonNode schemaNode = objectMapper.readTree(schemaJson);
            JsonSchema schema = schemaFactory.getSchema(schemaNode);
            JsonNode payloadNode = objectMapper.readTree(payloadJson);
            Set<ValidationMessage> messages = schema.validate(payloadNode);
            return messages.stream().map(ValidationMessage::getMessage).toList();
        } catch (Exception e) {
            return List.of("invalid schema or payload: " + e.getMessage());
        }
    }

    public List<String> validatePayloadOnly(String payloadJson) {
        try {
            objectMapper.readTree(payloadJson);
            return List.of();
        } catch (Exception e) {
            return List.of("invalid payload: " + e.getMessage());
        }
    }
}
