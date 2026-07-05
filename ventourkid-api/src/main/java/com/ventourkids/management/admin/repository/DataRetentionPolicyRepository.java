package com.ventourkids.management.admin.repository;

import com.ventourkids.management.admin.entity.DataRetentionPolicy;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface DataRetentionPolicyRepository extends JpaRepository<DataRetentionPolicy, UUID> {
    Optional<DataRetentionPolicy> findByCode(String code);
}
