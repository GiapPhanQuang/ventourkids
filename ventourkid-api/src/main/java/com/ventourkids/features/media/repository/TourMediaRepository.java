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

    @Query("""
            select m
            from TourMedia m
            where m.tourId = :tourId
              and m.status in :statuses
              and exists (
                  select 1
                  from MediaFaceMatch f
                  where f.media = m
                    and f.studentId = :studentId
                    and f.confidence >= :threshold
              )
            """)
    Page<TourMedia> findVisibleMediaForStudent(
            @Param("tourId") UUID tourId,
            @Param("studentId") UUID studentId,
            @Param("statuses") Collection<MediaStatus> statuses,
            @Param("threshold") java.math.BigDecimal threshold,
            Pageable pageable);

    @Query("""
            select m
            from TourMedia m
            where m.tourId = :tourId
              and m.status in :statuses
              and exists (
                  select 1
                  from MediaFaceMatch f
                  where f.media = m
                    and lower(f.studentDisplayName) like concat('%', :studentName, '%')
                    and f.confidence >= :threshold
              )
            """)
    Page<TourMedia> findVisibleMediaForStudentName(
            @Param("tourId") UUID tourId,
            @Param("studentName") String studentName,
            @Param("statuses") Collection<MediaStatus> statuses,
            @Param("threshold") java.math.BigDecimal threshold,
            Pageable pageable);
}
