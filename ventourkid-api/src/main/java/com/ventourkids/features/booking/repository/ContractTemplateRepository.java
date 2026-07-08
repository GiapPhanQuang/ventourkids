package com.ventourkids.features.booking.repository;

import com.ventourkids.features.booking.entity.ContractTemplate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ContractTemplateRepository extends JpaRepository<ContractTemplate, UUID> {
}
