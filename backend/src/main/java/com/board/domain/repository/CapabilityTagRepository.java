package com.board.domain.repository;

import com.board.domain.entity.CapabilityTag;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CapabilityTagRepository extends JpaRepository<CapabilityTag, String> {

    List<CapabilityTag> findAllByOrderByNameAsc();
}
