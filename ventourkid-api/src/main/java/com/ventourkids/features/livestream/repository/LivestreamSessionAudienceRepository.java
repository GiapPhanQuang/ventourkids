package com.ventourkids.features.livestream.repository;

import com.ventourkids.features.livestream.entity.LivestreamSessionAudience;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface LivestreamSessionAudienceRepository extends JpaRepository<LivestreamSessionAudience, UUID> {

    List<LivestreamSessionAudience> findBySessionId(UUID sessionId);

    void deleteBySessionId(UUID sessionId);
}
