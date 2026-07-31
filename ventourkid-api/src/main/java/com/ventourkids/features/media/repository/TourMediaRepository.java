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
import java.util.UUID;

@Repository
public interface TourMediaRepository extends JpaRepository<TourMedia, UUID> {
    Page<TourMedia> findByTourIdAndStatusIn(UUID tourId, Collection<MediaStatus> statuses, Pageable pageable);

    Page<TourMedia> findByTourIdAndActivityIdAndStatusIn(
            UUID tourId,
            UUID activityId,
            Collection<MediaStatus> statuses,
            Pageable pageable);

    Page<TourMedia> findByTourIdAndMediaTypeAndStatusIn(
            UUID tourId,
            MediaType mediaType,
            Collection<MediaStatus> statuses,
            Pageable pageable);

    Page<TourMedia> findByTourIdAndActivityIdAndMediaTypeAndStatusIn(
            UUID tourId,
            UUID activityId,
            MediaType mediaType,
            Collection<MediaStatus> statuses,
            Pageable pageable);

    Page<TourMedia> findByStatus(MediaStatus status, Pageable pageable);

    Page<TourMedia> findByTourIdAndStatus(UUID tourId, MediaStatus status, Pageable pageable);

    @Query(value = """
            SELECT m.*
              FROM tour_media m
              WHERE m.tour_id = :tourId
              AND (:activityId IS NULL OR m.activity_id = :activityId)
              AND m.status IN :statuses
              AND EXISTS (
                  SELECT 1
                  FROM media_face_matches f
                  WHERE f.media_id = m.id
                    AND f.student_id = :studentId
                    AND COALESCE(f.confidence, 0) >= :threshold
              )
            """,
            countQuery = """
            SELECT count(*)
              FROM tour_media m
              WHERE m.tour_id = :tourId
              AND (:activityId IS NULL OR m.activity_id = :activityId)
              AND m.status IN :statuses
              AND EXISTS (
                  SELECT 1
                  FROM media_face_matches f
                  WHERE f.media_id = m.id
                    AND f.student_id = :studentId
                    AND COALESCE(f.confidence, 0) >= :threshold
              )
            """,
            nativeQuery = true)
    Page<TourMedia> findVisibleMediaForStudent(
            @Param("tourId") UUID tourId,
            @Param("studentId") UUID studentId,
            @Param("activityId") UUID activityId,
            @Param("statuses") Collection<String> statuses,
            @Param("threshold") java.math.BigDecimal threshold,
            Pageable pageable);

    @Query(value = """
            SELECT m.*
              FROM tour_media m
              WHERE m.tour_id = :tourId
              AND (:activityId IS NULL OR m.activity_id = :activityId)
              AND m.status IN :statuses
              AND EXISTS (
                  SELECT 1
                  FROM media_face_matches f
                  WHERE f.media_id = m.id
                    AND lower(COALESCE(f.student_display_name, '')) LIKE concat('%', :studentName, '%')
                    AND COALESCE(f.confidence, 0) >= :threshold
              )
            """,
            countQuery = """
            SELECT count(*)
              FROM tour_media m
              WHERE m.tour_id = :tourId
              AND (:activityId IS NULL OR m.activity_id = :activityId)
              AND m.status IN :statuses
              AND EXISTS (
                  SELECT 1
                  FROM media_face_matches f
                  WHERE f.media_id = m.id
                    AND lower(COALESCE(f.student_display_name, '')) LIKE concat('%', :studentName, '%')
                    AND COALESCE(f.confidence, 0) >= :threshold
              )
            """,
            nativeQuery = true)
    Page<TourMedia> findVisibleMediaForStudentName(
            @Param("tourId") UUID tourId,
            @Param("studentName") String studentName,
            @Param("activityId") UUID activityId,
            @Param("statuses") Collection<String> statuses,
            @Param("threshold") java.math.BigDecimal threshold,
            Pageable pageable);
}
