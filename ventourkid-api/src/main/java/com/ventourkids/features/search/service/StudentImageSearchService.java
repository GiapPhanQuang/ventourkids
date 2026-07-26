package com.ventourkids.features.search.service;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.core.BulkRequest;
import co.elastic.clients.elasticsearch.core.BulkResponse;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.media.service.MediaStorageService;
import com.ventourkids.features.search.dto.MediaSearchResponse;
import com.ventourkids.features.search.dto.StudentImageSearchResponse;
import com.ventourkids.features.search.dto.StudentSearchReindexResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class StudentImageSearchService {
    private final ElasticsearchClient client;
    private final JdbcTemplate jdbcTemplate;
    private final MediaStorageService mediaStorageService;
    private final String studentsIndex;
    private final String mediaIndex;
    private final BigDecimal defaultMediaMatchThreshold;
    private static final String VIETNAMESE_SOURCE =
            "\u00e0\u00e1\u1ea1\u1ea3\u00e3\u00e2\u1ea7\u1ea5\u1ead\u1ea9\u1eab\u0103\u1eb1\u1eaf\u1eb7\u1eb3\u1eb5"
                    + "\u00e8\u00e9\u1eb9\u1ebb\u1ebd\u00ea\u1ec1\u1ebf\u1ec7\u1ec3\u1ec5"
                    + "\u00ec\u00ed\u1ecb\u1ec9\u0129"
                    + "\u00f2\u00f3\u1ecd\u1ecf\u00f5\u00f4\u1ed3\u1ed1\u1ed9\u1ed5\u1ed7\u01a1\u1edd\u1edb\u1ee3\u1edf\u1ee1"
                    + "\u00f9\u00fa\u1ee5\u1ee7\u0169\u01b0\u1eeb\u1ee9\u1ef1\u1eed\u1eef"
                    + "\u1ef3\u00fd\u1ef5\u1ef7\u1ef9\u0111";
    private static final String VIETNAMESE_TARGET =
            "aaaaaaaaaaaaaaaaaeeeeeeeeeeeiiiiiooooooooooooooooouuuuuuuuuuuyyyyyd";
    private static final String MOCK_MUSEUM_MEDIA_URL =
            "https://images.unsplash.com/photo-1529156069898-49953e39b3ac?auto=format&fit=crop&w=900&q=80";
    private static final Map<UUID, String> MOCK_MEDIA_URLS_BY_DOCUMENT_ID = Map.of(
            UUID.fromString("00000000-0000-4000-8000-00000000d101"), MOCK_MUSEUM_MEDIA_URL
    );
    private static final Map<String, String> MOCK_MEDIA_URLS_BY_RAW_URL = Map.of(
            "s3://ventourkids-mock/media/mock-tour-photo-001.jpg", MOCK_MUSEUM_MEDIA_URL
    );

    public StudentImageSearchService(
            ObjectProvider<ElasticsearchClient> clientProvider,
            JdbcTemplate jdbcTemplate,
            MediaStorageService mediaStorageService,
            @Value("${elasticsearch.indexes.students:ventourkids-students}") String studentsIndex,
            @Value("${elasticsearch.indexes.media:ventourkids-media}") String mediaIndex,
            @Value("${media.insightface.match-threshold:0.72}") BigDecimal defaultMediaMatchThreshold) {
        this.client = clientProvider.getIfAvailable();
        this.jdbcTemplate = jdbcTemplate;
        this.mediaStorageService = mediaStorageService;
        this.studentsIndex = studentsIndex;
        this.mediaIndex = mediaIndex;
        this.defaultMediaMatchThreshold = defaultMediaMatchThreshold;
    }

    public StudentImageSearchResponse searchStudents(
            String name,
            UUID schoolId,
            UUID classId,
            UUID tourId,
            Boolean enrolled,
            int page,
            int size) {
        requireQuery(name);
        int normalizedSize = normalizeSize(size);
        StudentImageSearchResponse elasticsearchResponse = searchStudentsFromElasticsearch(
                name, schoolId, classId, tourId, enrolled, page, normalizedSize);
        if (elasticsearchResponse != null && !elasticsearchResponse.hits().isEmpty()) {
            return elasticsearchResponse;
        }

        return searchStudentsFromDatabase(
                name,
                schoolId,
                classId,
                tourId,
                enrolled,
                page,
                normalizedSize);
    }

    public StudentSearchReindexResponse reindexStudents() {
        requireElasticsearch();
        clearStudentsIndex();

        long indexed = 0;
        long failed = 0;
        int pending = 0;
        BulkRequest.Builder bulk = new BulkRequest.Builder();
        List<Map<String, Object>> documents = studentIndexDocuments();

        for (Map<String, Object> document : documents) {
            String studentId = string(document.get("studentId"));
            if (!StringUtils.hasText(studentId)) {
                failed++;
                continue;
            }
            bulk.operations(operation -> operation.index(index -> index
                    .index(studentsIndex)
                    .id(studentId)
                    .document(document)));
            pending++;

            if (pending >= 500) {
                long[] result = flushStudentBulk(bulk);
                indexed += result[0];
                failed += result[1];
                bulk = new BulkRequest.Builder();
                pending = 0;
            }
        }

        if (pending > 0) {
            long[] result = flushStudentBulk(bulk);
            indexed += result[0];
            failed += result[1];
        }

        try {
            client.indices().refresh(refresh -> refresh.index(studentsIndex));
        } catch (IOException | RuntimeException exception) {
            throw new AppException("ES-004", "Unable to refresh Elasticsearch student index", HttpStatus.SERVICE_UNAVAILABLE);
        }

        return new StudentSearchReindexResponse(studentsIndex, indexed, failed);
    }

    private StudentImageSearchResponse searchStudentsFromElasticsearch(
            String name,
            UUID schoolId,
            UUID classId,
            UUID tourId,
            Boolean enrolled,
            int page,
            int size) {
        if (client == null) {
            return null;
        }
        try {
            SearchResponse<Map> response = client.search(s -> s
                            .index(studentsIndex)
                            .from(Math.max(0, page) * size)
                            .size(size)
                            .query(q -> q.bool(b -> {
                                b.must(m -> m.multiMatch(mm -> mm
                                        .query(name)
                                        .fields("fullName^3", "displayName^2")
                                        .fuzziness("AUTO")
                                        .operator(co.elastic.clients.elasticsearch._types.query_dsl.Operator.And)));
                                if (schoolId != null) {
                                    b.filter(f -> f.term(t -> t.field("schoolId").value(schoolId.toString())));
                                }
                                if (classId != null) {
                                    b.filter(f -> f.term(t -> t.field("classId").value(classId.toString())));
                                }
                                if (tourId != null) {
                                    b.filter(f -> f.term(t -> t.field("tourId").value(tourId.toString())));
                                }
                                if (Boolean.TRUE.equals(enrolled)) {
                                    b.filter(f -> f.term(t -> t.field("faceEnrollmentStatus").value("ACTIVE")));
                                }
                                return b;
                            }))
                            .sort(sort -> sort.score(sc -> sc.order(co.elastic.clients.elasticsearch._types.SortOrder.Desc)))
                            .sort(sort -> sort.field(f -> f.field("fullName.keyword").order(co.elastic.clients.elasticsearch._types.SortOrder.Asc))),
                    Map.class);
            List<StudentImageSearchResponse.StudentImageHit> hits = response.hits().hits().stream()
                    .map(hit -> toStudentHit(hit.source(), hit.score()))
                    .toList();
            long total = response.hits().total() == null ? hits.size() : response.hits().total().value();
            return new StudentImageSearchResponse(total, hits);
        } catch (IOException | RuntimeException exception) {
            return null;
        }
    }

    private void clearStudentsIndex() {
        try {
            boolean exists = client.indices().exists(existsRequest -> existsRequest.index(studentsIndex)).value();
            if (exists) {
                client.deleteByQuery(delete -> delete
                        .index(studentsIndex)
                        .query(query -> query.matchAll(matchAll -> matchAll))
                        .refresh(true));
            }
        } catch (IOException | RuntimeException exception) {
            throw new AppException("ES-004", "Unable to clear Elasticsearch student index", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    private long[] flushStudentBulk(BulkRequest.Builder bulk) {
        try {
            BulkResponse response = client.bulk(bulk.build());
            long failed = response.items().stream()
                    .filter(item -> item.error() != null)
                    .count();
            return new long[]{response.items().size() - failed, failed};
        } catch (IOException | RuntimeException exception) {
            throw new AppException("ES-004", "Unable to index Elasticsearch student documents", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    private List<Map<String, Object>> studentIndexDocuments() {
        boolean hasProfileImageUrlColumn = hasColumn("public", "booking_roster_students", "profile_image_url");
        boolean hasProfileImageDocumentMetadataIdColumn = hasColumn("public", "booking_roster_students", "profile_image_document_metadata_id");
        String groupColumn = rosterGroupColumn();
        String groupSelect = groupColumn == null
                ? "NULL::uuid AS class_id"
                : "brs.%s AS class_id".formatted(groupColumn);
        String enrollingStatusWhen = hasProfileImageUrlColumn
                ? "                           WHEN brs.profile_image_url IS NOT NULL THEN 'ENROLLING'\n"
                : "";
        String profileImageSelect = hasProfileImageUrlColumn
                ? "brs.profile_image_url"
                : "NULL::text";
        String profileImageDocumentMetadataSelect = hasProfileImageDocumentMetadataIdColumn
                ? "brs.profile_image_document_metadata_id"
                : "NULL::uuid";

        return jdbcTemplate.query("""
                SELECT brs.id AS student_id,
                       brs.school_id,
                       %s,
                       brs.operation_plan_id AS tour_id,
                       brs.class_name,
                       COALESCE(brs.full_name_masked, 'Student ' || brs.row_number) AS full_name,
                       CASE
                           WHEN EXISTS (
                               SELECT 1
                               FROM face_embedding fe
                               WHERE fe.roster_student_id = brs.id
                                 AND fe.status = 'ACTIVE'
                           ) THEN 'ACTIVE'
%s
                           ELSE 'NOT_ENROLLED'
                       END AS face_status,
                       %s AS profile_image_url,
                       %s AS profile_image_document_metadata_id,
                       brs.updated_at
                FROM booking_roster_students brs
                WHERE brs.roster_status = 'ACTIVE'
                ORDER BY brs.updated_at DESC NULLS LAST, brs.id
                """.formatted(groupSelect, enrollingStatusWhen, profileImageSelect, profileImageDocumentMetadataSelect),
                (rs, rowNum) -> {
                    UUID profileImageDocumentMetadataId = rs.getObject("profile_image_document_metadata_id", UUID.class);
                    Map<String, Object> document = new LinkedHashMap<>();
                    document.put("studentId", rs.getString("student_id"));
                    document.put("schoolId", rs.getString("school_id"));
                    document.put("classId", rs.getString("class_id"));
                    document.put("tourId", rs.getString("tour_id"));
                    document.put("fullName", rs.getString("full_name"));
                    document.put("displayName", displayName(rs.getString("full_name")));
                    document.put("grade", rs.getString("class_name"));
                    document.put("faceEnrollmentStatus", rs.getString("face_status") == null ? "NOT_ENROLLED" : rs.getString("face_status"));
                    document.put("primaryFaceImageUrl", rs.getString("profile_image_url"));
                    document.put("profileImageDocumentMetadataId", profileImageDocumentMetadataId == null ? null : profileImageDocumentMetadataId.toString());
                    document.put("updatedAt", rs.getTimestamp("updated_at") == null ? Instant.now().toString() : rs.getTimestamp("updated_at").toInstant().toString());
                    return document;
                });
    }

    private StudentImageSearchResponse searchStudentsFromDatabase(
            String name,
            UUID schoolId,
            UUID classId,
            UUID tourId,
            Boolean enrolled,
            int page,
            int size) {
        boolean hasRosterStudentIdColumn = hasColumn("public", "booking_roster_students", "student_id");
        boolean hasProfileImageUrlColumn = hasColumn("public", "booking_roster_students", "profile_image_url");
        boolean hasProfileImageDocumentMetadataIdColumn = hasColumn("public", "booking_roster_students", "profile_image_document_metadata_id");
        String studentIdentityExpression = hasRosterStudentIdColumn
                ? "coalesce(brs.student_id::text, brs.id::text)"
                : "brs.id::text";
        String groupColumn = rosterGroupColumn();
        String groupSelect = groupColumn == null
                ? "NULL::uuid AS class_id"
                : "brs.%s AS class_id".formatted(groupColumn);
        String enrollingStatusWhen = hasProfileImageUrlColumn
                ? "                        WHEN brs.profile_image_url IS NOT NULL THEN 'ENROLLING'\n"
                : "";
        String profileImageSelect = hasProfileImageUrlColumn
                ? "brs.profile_image_url"
                : "NULL::text";
        String profileImageDocumentMetadataSelect = hasProfileImageDocumentMetadataIdColumn
                ? "brs.profile_image_document_metadata_id"
                : "NULL::uuid";
        StringBuilder where = new StringBuilder("""
                WHERE brs.roster_status = 'ACTIVE'
                  AND (
                      lower(coalesce(brs.full_name_masked, '')) LIKE ?
                      OR lower(coalesce(brs.student_code_hash, '')) LIKE ?
                      OR lower(%s) LIKE ?
                      OR translate(lower(coalesce(brs.full_name_masked, '')), '%s', '%s') LIKE ?
                  )
                """.formatted(studentIdentityExpression, VIETNAMESE_SOURCE, VIETNAMESE_TARGET));
        List<Object> params = new ArrayList<>();
        String searchPattern = "%" + name.trim().toLowerCase() + "%";
        String normalizedSearchPattern = "%" + normalizeSearchText(name) + "%";
        params.add(searchPattern);
        params.add(searchPattern);
        params.add(searchPattern);
        params.add(normalizedSearchPattern);

        if (schoolId != null) {
            where.append(" AND brs.school_id = ?\n");
            params.add(schoolId);
        }
        if (classId != null) {
            if (groupColumn == null) {
                where.append(" AND false\n");
            } else {
                where.append(" AND brs.%s = ?\n".formatted(groupColumn));
                params.add(classId);
            }
        }
        if (tourId != null) {
            where.append(" AND brs.operation_plan_id = ?\n");
            params.add(tourId);
        }
        if (Boolean.TRUE.equals(enrolled)) {
            where.append("""
                    AND EXISTS (
                        SELECT 1
                        FROM face_embedding fe
                        WHERE fe.roster_student_id = brs.id
                          AND fe.status = 'ACTIVE'
                    )
                    """);
        }

        Long total = jdbcTemplate.queryForObject("""
                SELECT count(*)
                FROM booking_roster_students brs
                %s
                """.formatted(where),
                Long.class,
                params.toArray());

        List<Object> searchParams = new ArrayList<>(params);
        searchParams.add(size);
        searchParams.add(Math.max(0, page) * size);
        List<StudentImageSearchResponse.StudentImageHit> hits = jdbcTemplate.query("""
                SELECT
                    brs.id AS student_id,
                    brs.school_id,
                    %s,
                    brs.operation_plan_id AS tour_id,
                    brs.class_name,
                    COALESCE(brs.full_name_masked, 'Student ' || brs.row_number) AS full_name,
                    CASE
                        WHEN EXISTS (
                            SELECT 1
                            FROM face_embedding fe
                            WHERE fe.roster_student_id = brs.id
                              AND fe.status = 'ACTIVE'
                        ) THEN 'ACTIVE'
%s
                        ELSE 'NOT_ENROLLED'
                    END AS face_status,
                    %s AS profile_image_url,
                    %s AS profile_image_document_metadata_id,
                    CASE
                        WHEN lower(coalesce(brs.full_name_masked, '')) = ? THEN 3.0
                        WHEN lower(coalesce(brs.full_name_masked, '')) LIKE ? THEN 2.0
                        ELSE 1.0
                    END AS score
                FROM booking_roster_students brs
                %s
                ORDER BY score DESC, brs.updated_at DESC NULLS LAST, full_name ASC
                LIMIT ? OFFSET ?
                """.formatted(groupSelect, enrollingStatusWhen, profileImageSelect, profileImageDocumentMetadataSelect, where),
                (rs, rowNum) -> {
                    UUID profileImageDocumentMetadataId = rs.getObject("profile_image_document_metadata_id", UUID.class);
                    String profileImageUrl = profileImageUrl(profileImageDocumentMetadataId, rs.getString("profile_image_url"));
                    return new StudentImageSearchResponse.StudentImageHit(
                            rs.getObject("student_id", UUID.class),
                            rs.getString("full_name"),
                            rs.getString("class_name"),
                            rs.getString("face_status"),
                            profileImageUrl,
                            rs.getObject("school_id", UUID.class),
                            rs.getObject("class_id", UUID.class),
                            rs.getObject("tour_id", UUID.class),
                            rs.getDouble("score"));
                },
                prepend(searchParams, name.trim().toLowerCase(), searchPattern).toArray());

        return new StudentImageSearchResponse(total == null ? hits.size() : total, hits);
    }

    public MediaSearchResponse searchMedia(
            String studentName,
            UUID studentId,
            UUID tourId,
            UUID schoolId,
            Boolean approved,
            BigDecimal matchThreshold,
            int page,
            int size) {
        requireMediaSearchQuery(studentName, studentId);
        int normalizedSize = normalizeSize(size);
        BigDecimal effectiveThreshold = matchThreshold == null ? defaultMediaMatchThreshold : matchThreshold;
        MediaSearchResponse databaseResponse = searchMediaFromDatabase(studentName, studentId, tourId, schoolId, approved, effectiveThreshold, page, normalizedSize);
        if (!databaseResponse.hits().isEmpty()) {
            return databaseResponse;
        }
        if (studentId != null || client == null) {
            return databaseResponse;
        }
        try {
            SearchResponse<Map> response = client.search(s -> s
                            .index(mediaIndex)
                            .from(Math.max(0, page) * normalizedSize)
                            .size(normalizedSize)
                            .query(q -> q.bool(b -> {
                                b.must(m -> m.multiMatch(mm -> mm
                                        .query(studentName)
                                        .fields("taggedStudentNames^3", "caption")
                                        .fuzziness("AUTO")));
                                if (tourId != null) {
                                    b.filter(f -> f.term(t -> t.field("tourId").value(tourId.toString())));
                                }
                                if (schoolId != null) {
                                    b.filter(f -> f.term(t -> t.field("schoolId").value(schoolId.toString())));
                                }
                                if (approved == null || approved) {
                                    b.filter(f -> f.term(t -> t.field("moderationStatus").value("APPROVED")));
                                }
                                return b;
                            }))
                            .sort(sort -> sort.score(sc -> sc.order(co.elastic.clients.elasticsearch._types.SortOrder.Desc))),
                    Map.class);
            List<MediaSearchResponse.MediaHit> hits = response.hits().hits().stream()
                    .map(hit -> toMediaHit(hit.source(), hit.score()))
                    .toList();
            long total = response.hits().total() == null ? hits.size() : response.hits().total().value();
            return new MediaSearchResponse(total, hits);
        } catch (IOException | RuntimeException exception) {
            return databaseResponse;
        }
    }

    private MediaSearchResponse searchMediaFromDatabase(
            String studentName,
            UUID studentId,
            UUID tourId,
            UUID schoolId,
            Boolean approved,
            BigDecimal matchThreshold,
            int page,
            int size) {
        boolean hasRosterStudentIdColumn = hasColumn("public", "booking_roster_students", "student_id");
        String rosterJoin = hasRosterStudentIdColumn
                ? "LEFT JOIN booking_roster_students brs ON brs.id = mfm.student_id OR brs.student_id = mfm.student_id\n"
                : "LEFT JOIN booking_roster_students brs ON brs.id = mfm.student_id\n";
        String mediaFaceMatchFrom = """
                FROM tour_media tm
                JOIN LATERAL (
                    SELECT
                        CASE
                            WHEN COALESCE(face.value->>'studentId', face.value->>'student_id') ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
                            THEN COALESCE(face.value->>'studentId', face.value->>'student_id')::uuid
                            ELSE NULL
                        END AS student_id,
                        COALESCE(face.value->>'studentDisplayName', face.value->>'student_display_name') AS student_display_name,
                        COALESCE(NULLIF(face.value->>'confidence', '')::numeric, 0) AS confidence,
                        COALESCE(face.value->>'matchStatus', face.value->>'match_status') AS match_status
                    FROM jsonb_array_elements(COALESCE(tm.face_matches, '[]'::jsonb)) AS face(value)
                ) mfm ON true
                %s
                LEFT JOIN operation_plans op ON op.id = tm.tour_id
                LEFT JOIN bookings b ON b.id = op.booking_id
                LEFT JOIN user_profiles srp ON srp.id = b.school_representative_profile_id
                """.formatted(rosterJoin);
        StringBuilder where = new StringBuilder("""
                WHERE mfm.student_id IS NOT NULL
                  AND COALESCE(mfm.match_status, 'UNKNOWN') <> 'UNKNOWN'
                  AND mfm.confidence >= ?
                """);
        List<Object> params = new ArrayList<>();
        params.add(matchThreshold);

        if (studentId != null) {
            where.append(hasRosterStudentIdColumn
                    ? " AND (mfm.student_id = ? OR brs.id = ? OR brs.student_id = ?)\n"
                    : " AND (mfm.student_id = ? OR brs.id = ?)\n");
            params.add(studentId);
            params.add(studentId);
            if (hasRosterStudentIdColumn) {
                params.add(studentId);
            }
        } else {
            where.append("""
                  AND (
                      lower(coalesce(mfm.student_display_name, '')) LIKE ?
                      OR lower(coalesce(brs.full_name_masked, '')) LIKE ?
                      OR lower(coalesce(brs.student_code_hash, '')) LIKE ?
                      OR lower(mfm.student_id::text) LIKE ?
                      OR translate(lower(coalesce(mfm.student_display_name, '')), '%s', '%s') LIKE ?
                      OR translate(lower(coalesce(brs.full_name_masked, '')), '%s', '%s') LIKE ?
                  )
                """.formatted(VIETNAMESE_SOURCE, VIETNAMESE_TARGET, VIETNAMESE_SOURCE, VIETNAMESE_TARGET));
            String searchPattern = "%" + studentName.trim().toLowerCase() + "%";
            String normalizedSearchPattern = "%" + normalizeSearchText(studentName) + "%";
            params.add(searchPattern);
            params.add(searchPattern);
            params.add(searchPattern);
            params.add(searchPattern);
            params.add(normalizedSearchPattern);
            params.add(normalizedSearchPattern);
        }

        if (tourId != null) {
            where.append(" AND tm.tour_id = ?\n");
            params.add(tourId);
        }
        if (schoolId != null) {
            where.append(" AND (brs.school_id = ? OR srp.school_id = ?)\n");
            params.add(schoolId);
            params.add(schoolId);
        }
        if (approved == null || approved) {
            where.append(" AND tm.status = 'APPROVED'\n");
        }

        Long total = jdbcTemplate.queryForObject("""
                SELECT count(DISTINCT tm.id)
                %s
                %s
                """.formatted(mediaFaceMatchFrom, where),
                Long.class,
                params.toArray());

        List<Object> searchParams = new ArrayList<>(params);
        searchParams.add(size);
        searchParams.add(Math.max(0, page) * size);
        List<MediaSearchResponse.MediaHit> hits = jdbcTemplate.query("""
                SELECT
                    tm.id AS media_id,
                    tm.document_metadata_id,
                    concat(lower(dm.storage_provider), '://', dm.bucket_name, '/', dm.object_key) AS raw_file_url,
                    tm.status,
                    COALESCE(tm.captured_at, tm.created_at) AS taken_at,
                    max(mfm.confidence) AS score,
                    string_agg(DISTINCT COALESCE(mfm.student_display_name, brs.full_name_masked, mfm.student_id::text), '||') AS tagged_student_names
                %s
                JOIN document_metadata dm ON dm.id = tm.document_metadata_id
                %s
                GROUP BY tm.id, tm.document_metadata_id, dm.storage_provider, dm.bucket_name, dm.object_key, tm.status, tm.captured_at, tm.created_at
                ORDER BY max(mfm.confidence) DESC, COALESCE(tm.captured_at, tm.created_at) DESC
                LIMIT ? OFFSET ?
                """.formatted(mediaFaceMatchFrom, where),
                (rs, rowNum) -> {
                    UUID documentMetadataId = rs.getObject("document_metadata_id", UUID.class);
                    String rawFileUrl = rs.getString("raw_file_url");
                    String fileUrl = mediaUrl(documentMetadataId, rawFileUrl);
                    return new MediaSearchResponse.MediaHit(
                            rs.getObject("media_id", UUID.class),
                            fileUrl,
                            fileUrl,
                            splitNames(rs.getString("tagged_student_names")),
                            rs.getString("status"),
                            rs.getTimestamp("taken_at") == null ? null : rs.getTimestamp("taken_at").toInstant(),
                            rs.getBigDecimal("score") == null ? null : rs.getBigDecimal("score").doubleValue());
                },
                searchParams.toArray());

        return new MediaSearchResponse(total == null ? hits.size() : total, hits);
    }

    private StudentImageSearchResponse.StudentImageHit toStudentHit(Map source, Double score) {
        return new StudentImageSearchResponse.StudentImageHit(
                uuid(source.get("studentId")),
                string(source.get("fullName")),
                string(source.get("grade")),
                string(source.get("faceEnrollmentStatus")),
                profileImageUrl(uuid(source.get("profileImageDocumentMetadataId")), string(source.get("primaryFaceImageUrl"))),
                uuid(source.get("schoolId")),
                uuid(source.get("classId")),
                uuid(source.get("tourId")),
                score);
    }

    private MediaSearchResponse.MediaHit toMediaHit(Map source, Double score) {
        return new MediaSearchResponse.MediaHit(
                uuid(source.get("mediaId")),
                string(source.get("fileUrl")),
                string(source.get("thumbnailUrl")),
                stringList(source.get("taggedStudentNames")),
                string(source.get("moderationStatus")),
                instant(source.get("takenAt")),
                score);
    }

    private void requireElasticsearch() {
        if (client == null) {
            throw new AppException("ES-000", "Elasticsearch is disabled", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    private void requireQuery(String value) {
        if (!StringUtils.hasText(value)) {
            throw new AppException("ES-003", "Search query is required", HttpStatus.BAD_REQUEST);
        }
    }

    private void requireMediaSearchQuery(String studentName, UUID studentId) {
        if (studentId == null && !StringUtils.hasText(studentName)) {
            throw new AppException("ES-003", "Student name or student ID is required", HttpStatus.BAD_REQUEST);
        }
    }

    private int normalizeSize(int size) {
        return Math.max(1, Math.min(100, size));
    }

    private UUID uuid(Object value) {
        return value == null ? null : UUID.fromString(String.valueOf(value));
    }

    private String string(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private Instant instant(Object value) {
        return value == null ? null : Instant.parse(String.valueOf(value));
    }

    private String displayName(String fullName) {
        if (!StringUtils.hasText(fullName)) {
            return "";
        }
        String[] parts = fullName.trim().split("\\s+");
        return parts[parts.length - 1];
    }

    private List<String> stringList(Object value) {
        if (value instanceof List<?> list) {
            return list.stream().map(String::valueOf).toList();
        }
        return value == null ? List.of() : List.of(String.valueOf(value));
    }

    private List<String> splitNames(String value) {
        if (!StringUtils.hasText(value)) {
            return List.of();
        }
        return Arrays.stream(value.split("\\|\\|"))
                .filter(StringUtils::hasText)
                .distinct()
                .toList();
    }

    private String mediaUrl(UUID documentMetadataId, String fallback) {
        String mockUrl = mockMediaUrl(documentMetadataId, fallback);
        if (mockUrl != null) {
            return mockUrl;
        }
        try {
            return mediaStorageService.generatePresignedGetUrl(documentMetadataId);
        } catch (RuntimeException exception) {
            return fallback;
        }
    }

    private String profileImageUrl(UUID documentMetadataId, String fallback) {
        if (documentMetadataId == null) {
            return fallback;
        }
        return mediaUrl(documentMetadataId, fallback);
    }

    private String mockMediaUrl(UUID documentMetadataId, String fallback) {
        String byDocumentId = documentMetadataId == null ? null : MOCK_MEDIA_URLS_BY_DOCUMENT_ID.get(documentMetadataId);
        if (StringUtils.hasText(byDocumentId)) {
            return byDocumentId;
        }
        return StringUtils.hasText(fallback) ? MOCK_MEDIA_URLS_BY_RAW_URL.get(fallback) : null;
    }

    private String normalizeSearchText(String value) {
        String normalized = Normalizer.normalize(value.trim().toLowerCase(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return normalized
                .replace('đ', 'd')
                .replace('Đ', 'D');
    }

    private List<Object> prepend(List<Object> values, Object... prefix) {
        List<Object> result = new ArrayList<>(prefix.length + values.size());
        result.addAll(Arrays.asList(prefix));
        result.addAll(values);
        return result;
    }

    private boolean hasColumn(String schema, String table, String column) {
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
        } catch (RuntimeException exception) {
            return false;
        }
    }

    private String rosterGroupColumn() {
        if (hasColumn("public", "booking_roster_students", "operation_group_id")) {
            return "operation_group_id";
        }
        if (hasColumn("public", "booking_roster_students", "class_id")) {
            return "class_id";
        }
        return null;
    }
}
