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

    Page<TourMedia> findByTourIdAndMediaTypeAndStatusIn(
            UUID tourId,
            MediaType mediaType,
            Collection<MediaStatus> statuses,
            Pageable pageable);

    Page<TourMedia> findByStatus(MediaStatus status, Pageable pageable);

    Page<TourMedia> findByTourIdAndStatus(UUID tourId, MediaStatus status, Pageable pageable);

    @Query(value = """
            SELECT m.*
            FROM tour_media m
            WHERE m.tour_id = :tourId
              AND m.status IN :statuses
              AND EXISTS (
                  SELECT 1
                  FROM jsonb_array_elements(COALESCE(m.face_matches, '[]'::jsonb)) AS f
                  WHERE CASE
                          WHEN NULLIF(COALESCE(f->>'studentId', f->>'student_id'), '') ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
                          THEN NULLIF(COALESCE(f->>'studentId', f->>'student_id'), '')::uuid
                          ELSE NULL
                        END = :studentId
                    AND COALESCE(NULLIF(f->>'confidence', '')::numeric, 0) >= :threshold
              )
            """,
            countQuery = """
            SELECT count(*)
            FROM tour_media m
            WHERE m.tour_id = :tourId
              AND m.status IN :statuses
              AND EXISTS (
                  SELECT 1
                  FROM jsonb_array_elements(COALESCE(m.face_matches, '[]'::jsonb)) AS f
                  WHERE CASE
                          WHEN NULLIF(COALESCE(f->>'studentId', f->>'student_id'), '') ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
                          THEN NULLIF(COALESCE(f->>'studentId', f->>'student_id'), '')::uuid
                          ELSE NULL
                        END = :studentId
                    AND COALESCE(NULLIF(f->>'confidence', '')::numeric, 0) >= :threshold
              )
            """,
            nativeQuery = true)
    Page<TourMedia> findVisibleMediaForStudent(
            @Param("tourId") UUID tourId,
            @Param("studentId") UUID studentId,
            @Param("statuses") Collection<String> statuses,
            @Param("threshold") java.math.BigDecimal threshold,
            Pageable pageable);

    @Query(value = """
            SELECT m.*
            FROM tour_media m
            WHERE m.tour_id = :tourId
              AND m.status IN :statuses
              AND EXISTS (
                  SELECT 1
                  FROM jsonb_array_elements(COALESCE(m.face_matches, '[]'::jsonb)) AS f
                  WHERE lower(COALESCE(f->>'studentDisplayName', f->>'student_display_name', '')) LIKE concat('%', :studentName, '%')
                    AND COALESCE(NULLIF(f->>'confidence', '')::numeric, 0) >= :threshold
              )
            """,
            countQuery = """
            SELECT count(*)
            FROM tour_media m
            WHERE m.tour_id = :tourId
              AND m.status IN :statuses
              AND EXISTS (
                  SELECT 1
                  FROM jsonb_array_elements(COALESCE(m.face_matches, '[]'::jsonb)) AS f
                  WHERE lower(COALESCE(f->>'studentDisplayName', f->>'student_display_name', '')) LIKE concat('%', :studentName, '%')
                    AND COALESCE(NULLIF(f->>'confidence', '')::numeric, 0) >= :threshold
              )
            """,
            nativeQuery = true)
    Page<TourMedia> findVisibleMediaForStudentName(
            @Param("tourId") UUID tourId,
            @Param("studentName") String studentName,
            @Param("statuses") Collection<String> statuses,
            @Param("threshold") java.math.BigDecimal threshold,
            Pageable pageable);
}
