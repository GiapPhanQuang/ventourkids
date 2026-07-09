package com.ventourkids.features.media.repository;

import com.ventourkids.features.media.entity.MediaAuditEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface MediaAuditEventRepository extends JpaRepository<MediaAuditEvent, UUID> {
}
