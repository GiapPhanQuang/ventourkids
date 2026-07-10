package com.ventourkids.features.aiassistant.repository;

import com.ventourkids.features.aiassistant.entity.AiFaqEntry;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AiFaqEntryRepository extends JpaRepository<AiFaqEntry, UUID> {
    List<AiFaqEntry> findAllByOrderBySortOrderAscQuestionAsc();
}
