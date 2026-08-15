package com.ventourkids.features.media.repository;

import com.ventourkids.features.media.entity.MediaStatus;
import com.ventourkids.features.media.entity.MediaType;
import com.ventourkids.features.media.entity.TourMedia;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
public interface TourMediaRepository extends JpaRepository<TourMedia, UUID> {

    Page<TourMedia> findByStatus(MediaStatus status, Pageable pageable);

    Page<TourMedia> findByTourIdAndStatus(UUID tourId, MediaStatus status, Pageable pageable);

    @Query(value = """
            SELECT id
            FROM tour_media
            WHERE interactions->>'livestreamSessionId' = :sessionId
            LIMIT 1
            """, nativeQuery = true)
    java.util.Optional<UUID> findIdByLivestreamSessionId(@Param("sessionId") String sessionId);

    List<TourMedia> findByTourIdAndStatusAndIncidentIdIsNull(UUID tourId, MediaStatus status);

    /**
     * Timeline chung của tour. mediaType/activityId/checkpointId đều tùy chọn nên newsfeed
     * có thể kết hợp bộ lọc mà không cần thêm một biến thể query cho mỗi tổ hợp.
     */
    @Query("""
            SELECT m FROM TourMedia m
            WHERE m.tourId = :tourId
              AND m.status IN :statuses
              AND (:mediaType IS NULL OR m.mediaType = :mediaType)
              AND (:activityId IS NULL OR m.activityId = :activityId)
              AND (:checkpointId IS NULL OR m.checkpointId = :checkpointId)
            """)
    Page<TourMedia> findTimeline(
            @Param("tourId") UUID tourId,
            @Param("mediaType") MediaType mediaType,
            @Param("activityId") UUID activityId,
            @Param("checkpointId") UUID checkpointId,
            @Param("statuses") Collection<MediaStatus> statuses,
            Pageable pageable);

    /** Ảnh mà InsightFace nhận diện đúng học sinh này (theo roster student id). */
    @Query("""
            SELECT m FROM TourMedia m
            WHERE m.tourId = :tourId
              AND m.status IN :statuses
              AND (:mediaType IS NULL OR m.mediaType = :mediaType)
              AND (:activityId IS NULL OR m.activityId = :activityId)
              AND (:checkpointId IS NULL OR m.checkpointId = :checkpointId)
              AND EXISTS (
                  SELECT 1 FROM MediaFaceMatch f
                  WHERE f.mediaId = m.id
                    AND f.studentId = :studentId
                    AND COALESCE(f.confidence, 0) >= :threshold
              )
            """)
    Page<TourMedia> findVisibleMediaForStudent(
            @Param("tourId") UUID tourId,
            @Param("studentId") UUID studentId,
            @Param("mediaType") MediaType mediaType,
            @Param("activityId") UUID activityId,
            @Param("checkpointId") UUID checkpointId,
            @Param("statuses") Collection<MediaStatus> statuses,
            @Param("threshold") java.math.BigDecimal threshold,
            Pageable pageable);

    /** Tìm theo tên hiển thị đã gắn cho khuôn mặt; chỉ dành cho actor được tìm mọi học sinh. */
    @Query("""
            SELECT m FROM TourMedia m
            WHERE m.tourId = :tourId
              AND m.status IN :statuses
              AND (:mediaType IS NULL OR m.mediaType = :mediaType)
              AND (:activityId IS NULL OR m.activityId = :activityId)
              AND (:checkpointId IS NULL OR m.checkpointId = :checkpointId)
              AND EXISTS (
                  SELECT 1 FROM MediaFaceMatch f
                  WHERE f.mediaId = m.id
                    AND lower(COALESCE(f.studentDisplayName, '')) LIKE CONCAT('%', :studentName, '%')
                    AND COALESCE(f.confidence, 0) >= :threshold
              )
            """)
    Page<TourMedia> findVisibleMediaForStudentName(
            @Param("tourId") UUID tourId,
            @Param("studentName") String studentName,
            @Param("mediaType") MediaType mediaType,
            @Param("activityId") UUID activityId,
            @Param("checkpointId") UUID checkpointId,
            @Param("statuses") Collection<MediaStatus> statuses,
            @Param("threshold") java.math.BigDecimal threshold,
            Pageable pageable);
}
