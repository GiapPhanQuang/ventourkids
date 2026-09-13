package com.ventourkids.features.media.repository;

import com.ventourkids.features.media.dto.MediaItemResponse;
import com.ventourkids.features.media.entity.FaceProcessingStatus;
import com.ventourkids.features.media.entity.MediaStatus;
import com.ventourkids.features.media.entity.MediaType;
import com.ventourkids.features.media.mapper.TourMediaMapper;
import com.ventourkids.features.media.service.MediaStorageService;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * JDBC repository for tour media queries that cannot be expressed as simple JPA operations.
 */
@Repository
public class TourMediaJdbcRepository {

    private final JdbcTemplate jdbcTemplate;
    private final MediaStorageService mediaStorageService;
    private final TourMediaMapper mapper;

    public TourMediaJdbcRepository(JdbcTemplate jdbcTemplate,
                                    MediaStorageService mediaStorageService,
                                    TourMediaMapper mapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.mediaStorageService = mediaStorageService;
        this.mapper = mapper;
    }

    public String findOperationPlanStatus(UUID tourId) {
        try {
            return jdbcTemplate.queryForObject(
                    "SELECT status FROM operation_plans WHERE id = ?",
                    String.class,
                    tourId);
        } catch (org.springframework.dao.EmptyResultDataAccessException ex) {
            return null;
        }
    }

    public List<UUID> findLinkedRosterStudentIds(UUID actorId, UUID tourId) {
        return jdbcTemplate.queryForList("""
                SELECT DISTINCT brs.id
                FROM booking_roster_students brs
                JOIN parent_links pl
                    ON (
                        (pl.link_type = 'TRIP'
                            AND pl.roster_student_id = brs.id
                            AND pl.operation_plan_id = brs.operation_plan_id)
                        OR (pl.link_type = 'CHILD'
                            AND (pl.roster_student_id = brs.id
                                 OR (pl.student_id IS NOT NULL AND pl.student_id = brs.student_id)))
                       )
                   AND COALESCE(pl.status, 'ACTIVE') IN ('ACTIVE', 'VERIFIED')
                   AND COALESCE(pl.link_status, 'ACTIVE') = 'ACTIVE'
                   AND pl.revoked_at IS NULL
                   AND (pl.expires_at IS NULL OR pl.expires_at > now())
                LEFT JOIN user_profiles up
                    ON up.id = pl.parent_profile_id
                WHERE brs.operation_plan_id = ?
                  AND (up.account_id = ? OR pl.parent_user_id = ?)
                """,
                UUID.class,
                tourId,
                actorId,
                actorId);
    }

    public long countPendingReview(UUID tourId) {
        StringBuilder where = new StringBuilder("WHERE tm.status = ?\n");
        List<Object> params = new ArrayList<>();
        params.add(MediaStatus.PENDING_REVIEW.name());
        if (tourId != null) {
            where.append("  AND tm.tour_id = ?\n");
            params.add(tourId);
        }
        Long total = jdbcTemplate.queryForObject("""
                SELECT count(*)
                FROM tour_media tm
                %s
                """.formatted(where),
                Long.class,
                params.toArray());
        return total == null ? 0L : total;
    }

    public List<MediaItemResponse> findPendingReviewPage(UUID tourId, Pageable pageable,
                                                          String groupSelect,
                                                          java.util.function.Function<UUID, List<?>> faceMatchFetcher) {
        StringBuilder where = new StringBuilder("WHERE tm.status = ?\n");
        List<Object> params = new ArrayList<>();
        params.add(MediaStatus.PENDING_REVIEW.name());
        if (tourId != null) {
            where.append("  AND tm.tour_id = ?\n");
            params.add(tourId);
        }
        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(pageable.getPageSize());
        pageParams.add(pageable.getOffset());
        return jdbcTemplate.query("""
                SELECT
                    tm.id,
                    tm.tour_id,
                    tm.activity_id,
                    tm.checkpoint_id,
                    %s AS group_id,
                    tm.uploader_account_id,
                    tm.uploader_role,
                    tm.document_metadata_id,
                    tm.media_type,
                    tm.status,
                    tm.caption,
                    tm.rejection_reason,
                    tm.face_processing_status,
                    tm.face_processing_error,
                    tm.captured_at,
                    tm.created_at
                FROM tour_media tm
                %s
                ORDER BY %s
                LIMIT ? OFFSET ?
                """.formatted(groupSelect, where, reviewQueueOrderBy(pageable.getSort())),
                (rs, rowNum) -> {
                    UUID documentMetadataId = rs.getObject("document_metadata_id", UUID.class);
                    UUID mediaId = rs.getObject("id", UUID.class);
                    return new MediaItemResponse(
                            mediaId,
                            rs.getObject("tour_id", UUID.class),
                            rs.getObject("activity_id", UUID.class),
                            rs.getObject("checkpoint_id", UUID.class),
                            rs.getObject("group_id", UUID.class),
                            rs.getObject("uploader_account_id", UUID.class),
                            rs.getString("uploader_role"),
                            documentMetadataId,
                            mediaStorageService.generatePresignedGetUrl(documentMetadataId),
                            MediaType.valueOf(rs.getString("media_type")),
                            MediaStatus.valueOf(rs.getString("status")),
                            rs.getString("caption"),
                            rs.getString("rejection_reason"),
                            FaceProcessingStatus.valueOf(rs.getString("face_processing_status")),
                            rs.getString("face_processing_error"),
                            instant(rs.getTimestamp("captured_at")),
                            instant(rs.getTimestamp("created_at")),
                            mapper.toFaceResponses((List) faceMatchFetcher.apply(mediaId)),
                            mapper.toInteractionResponse(null, null),
                            null,
                            false);
                },
                pageParams.toArray());
    }

    public boolean hasColumn(String schema, String table, String column) {
        try {
            Boolean exists = jdbcTemplate.queryForObject("""
                    SELECT EXISTS (
                        SELECT 1
                        FROM information_schema.columns
                        WHERE table_schema = ?
                          AND table_name = ?
                          AND column_name = ?
                    )
                    """,
                    Boolean.class,
                    schema,
                    table,
                    column);
            return Boolean.TRUE.equals(exists);
        } catch (RuntimeException ex) {
            return false;
        }
    }

    private String reviewQueueOrderBy(Sort sort) {
        if (sort == null || sort.isUnsorted()) {
            return "tm.created_at DESC";
        }
        return sort.stream()
                .map(order -> {
                    String column = switch (order.getProperty()) {
                        case "createdAt", "created_at" -> "tm.created_at";
                        case "capturedAt", "captured_at" -> "tm.captured_at";
                        case "status" -> "tm.status";
                        case "mediaType", "media_type" -> "tm.media_type";
                        default -> "tm.created_at";
                    };
                    return column + (order.isAscending() ? " ASC" : " DESC");
                })
                .distinct()
                .collect(java.util.stream.Collectors.joining(", "));
    }

    private static Instant instant(Timestamp ts) {
        return ts == null ? null : ts.toInstant();
    }
}
