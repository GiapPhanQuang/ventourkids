package com.ventourkids.features.booking.repository;

import com.ventourkids.features.booking.entity.ContractTemplate;
import com.ventourkids.features.booking.entity.ContractTemplateStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.List;
import java.util.UUID;

public interface ContractTemplateRepository extends JpaRepository<ContractTemplate, UUID> {
    /** Template mặc định khi tạo hợp đồng: bản ACTIVE mới nhất (ADR-ALT-03). */
    Optional<ContractTemplate> findFirstByStatusOrderByVersionDescCreatedAtDesc(ContractTemplateStatus status);

    long countByStatus(ContractTemplateStatus status);

    List<ContractTemplate> findAllByOrderByCreatedAtDesc();

    Optional<ContractTemplate> findFirstByNameOrderByVersionDesc(String name);
}
