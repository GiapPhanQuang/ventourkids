package com.ventourkids.features.identity.repository;

import com.ventourkids.features.identity.entity.SchoolDedupeKey;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface SchoolDedupeKeyRepository extends JpaRepository<SchoolDedupeKey, UUID> {
    List<SchoolDedupeKey> findByKeyTypeAndKeyValue(String keyType, String keyValue);
    void deleteBySchoolId(UUID schoolId);
}
