package com.board;

import com.board.domain.DomainException;
import com.board.domain.service.ContractValidator;
import com.board.infrastructure.scheduling.LeaseSweeper;
import com.board.infrastructure.config.LeaseProperties;
import com.board.domain.service.ClaimService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ContractAndRuleTest {

    private final ContractValidator validator = new ContractValidator(new ObjectMapper());

    private static final String SCHEMA = """
            {"type":"object","required":["name","score"],
             "properties":{"name":{"type":"string"},"score":{"type":"integer","minimum":0}}}
            """;

    @Test
    void validPayloadHasNoViolations() {
        assertTrue(validator.validate(SCHEMA, "{\"name\":\"x\",\"score\":3}").isEmpty());
    }

    @Test
    void missingRequiredFieldReported() {
        List<String> errors = validator.validate(SCHEMA, "{\"name\":\"x\"}");
        assertFalse(errors.isEmpty());
        assertTrue(errors.stream().anyMatch(e -> e.contains("score")));
    }

    @Test
    void wrongTypeReported() {
        List<String> errors = validator.validate(SCHEMA, "{\"name\":\"x\",\"score\":\"bad\"}");
        assertFalse(errors.isEmpty());
    }

    @Test
    void constraintViolationReported() {
        List<String> errors = validator.validate(SCHEMA, "{\"name\":\"x\",\"score\":-1}");
        assertFalse(errors.isEmpty());
    }

    @Test
    void malformedSchemaOrPayloadReportedInsteadOfThrowing() {
        assertTrue(validator.validate("{bad", "{}").stream().anyMatch(e -> e.startsWith("invalid schema")));
        assertTrue(validator.validate(SCHEMA, "{bad").stream().anyMatch(e -> e.startsWith("invalid schema")));
    }

    @Test
    void nullSchemaReturnsViolation() {
        assertDoesNotThrow(() -> validator.validate(null, "{}"));
        assertFalse(validator.validate(null, "{}").isEmpty());
    }

    @Test
    void leaseSweeperDelegatesToClaimService() {
        ClaimService claimService = mock(ClaimService.class);
        LeaseProperties props = new LeaseProperties();
        new LeaseSweeper(claimService, props).sweep();
        verify(claimService, times(1)).sweepExpired();
    }
}
