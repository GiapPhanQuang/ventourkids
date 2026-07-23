package com.ventourkids.management.admin.repository;

import com.ventourkids.management.admin.entity.SystemPolicy;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface SystemPolicyRepository extends JpaRepository<SystemPolicy, UUID> {
    Optional<SystemPolicy> findByCode(String code);

    Optional<SystemPolicy> findByCategoryAndCode(String category, String code);

    java.util.List<SystemPolicy> findByCategoryOrderByCode(String category);
}
