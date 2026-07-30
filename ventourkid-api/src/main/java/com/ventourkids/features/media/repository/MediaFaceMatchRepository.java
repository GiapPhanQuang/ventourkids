package com.ventourkids.features.media.repository;

import com.ventourkids.features.media.entity.MediaFaceMatch;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface MediaFaceMatchRepository extends JpaRepository<MediaFaceMatch, UUID> {
    List<MediaFaceMatch> findByMediaId(UUID mediaId);

    long countByMediaId(UUID mediaId);

    void deleteByMediaId(UUID mediaId);
}
