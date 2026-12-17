package com.board;

import com.board.domain.DomainException;
import com.board.domain.entity.CapabilityTag;
import com.board.domain.repository.CapabilityTagRepository;
import com.board.domain.service.CapabilityTagService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
class CapabilityTagTest {

    @Autowired
    CapabilityTagService service;
    @Autowired
    CapabilityTagRepository repository;
    @Autowired
    DatabaseCleaner cleaner;

    @MockBean
    Clock clock;

    @BeforeEach
    void setUp() {
        cleaner.clean();
        when(clock.instant()).thenReturn(Instant.parse("2026-01-01T00:00:00Z"));
    }

    @Test
    void addNormalizesAndPersistsTag() {
        String name = service.add("  design  ");
        assertEquals("DESIGN", name);
        assertTrue(repository.existsById("DESIGN"));
        assertEquals(Instant.parse("2026-01-01T00:00:00Z"), repository.findById("DESIGN").orElseThrow().getCreatedAt());
    }

    @Test
    void addIsIdempotent() {
        service.add("RESEARCH");
        service.add("research");
        assertEquals(1, repository.count());
        assertEquals("RESEARCH", service.add("RESEARCH"));
    }

    @Test
    void listReturnsSortedNames() {
        service.add("ZCODE");
        service.add("ALPHA");
        List<String> names = service.list();
        assertEquals(List.of("ALPHA", "ZCODE"), names);
    }

    @Test
    void addRejectsBlankAndOversizedTags() {
        assertThrows(DomainException.class, () -> service.add("   "));
        assertThrows(DomainException.class, () -> service.add(null));
        assertThrows(DomainException.class, () -> service.add("x".repeat(65)));
    }
}
