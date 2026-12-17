package com.board.domain.service;

import com.board.domain.DomainException;
import com.board.domain.entity.CapabilityTag;
import com.board.domain.repository.CapabilityTagRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;

@Service
public class CapabilityTagService {

    private final CapabilityTagRepository repository;
    private final Clock clock;

    public CapabilityTagService(CapabilityTagRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    public List<String> list() {
        return repository.findAllByOrderByNameAsc().stream().map(CapabilityTag::getName).toList();
    }

    @Transactional
    public String add(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new DomainException("CAPABILITY_TAG_INVALID", "capability tag is blank");
        }
        String name = raw.trim().toUpperCase();
        if (name.length() > 64) {
            throw new DomainException("CAPABILITY_TAG_INVALID", "capability tag too long");
        }
        if (repository.existsById(name)) {
            return name;
        }
        repository.save(new CapabilityTag(name, clock.instant()));
        return name;
    }
}
