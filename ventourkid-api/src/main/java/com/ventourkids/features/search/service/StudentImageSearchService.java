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
import com.ventourkids.features.search.repository.SearchSourceJdbcRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class StudentImageSearchService {
    private final ElasticsearchClient client;
    private final SearchSourceJdbcRepository searchSourceRepo;
    private final MediaStorageService mediaStorageService;
    private final String studentsIndex;
    private final String mediaIndex;
    private final BigDecimal defaultMediaMatchThreshold;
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
            SearchSourceJdbcRepository searchSourceRepo,
            MediaStorageService mediaStorageService,
            @Value("${elasticsearch.indexes.students:ventourkids-students}") String studentsIndex,
            @Value("${elasticsearch.indexes.media:ventourkids-media}") String mediaIndex,
            @Value("${media.insightface.match-threshold:0.72}") BigDecimal defaultMediaMatchThreshold) {
        this.client = clientProvider.getIfAvailable();
        this.searchSourceRepo = searchSourceRepo;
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

        return searchStudentsFromDatabase(name, schoolId, classId, tourId, enrolled, page, normalizedSize);
    }

    public StudentSearchReindexResponse reindexStudents() {
        requireElasticsearch();
        clearStudentsIndex();

        long indexed = 0;
        long failed = 0;
        int pending = 0;
        BulkRequest.Builder bulk = new BulkRequest.Builder();

        boolean hasProfileImageUrlColumn = searchSourceRepo.hasColumn("public", "booking_roster_students", "profile_image_url");
        boolean hasProfileImageDocumentMetadataIdColumn = searchSourceRepo.hasColumn("public", "booking_roster_students", "profile_image_document_metadata_id");
        String groupColumn = searchSourceRepo.rosterGroupColumn();
        List<Map<String, Object>> documents = searchSourceRepo.findStudentsForIndex(
                hasProfileImageUrlColumn, hasProfileImageDocumentMetadataIdColumn, groupColumn);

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

    private StudentImageSearchResponse searchStudentsFromDatabase(
            String name,
            UUID schoolId,
            UUID classId,
            UUID tourId,
            Boolean enrolled,
            int page,
            int size) {
        boolean hasRosterStudentIdColumn = searchSourceRepo.hasColumn("public", "booking_roster_students", "student_id");
        boolean hasProfileImageUrlColumn = searchSourceRepo.hasColumn("public", "booking_roster_students", "profile_image_url");
        boolean hasProfileImageDocumentMetadataIdColumn = searchSourceRepo.hasColumn("public", "booking_roster_students", "profile_image_document_metadata_id");
        String groupColumn = searchSourceRepo.rosterGroupColumn();

        long total = searchSourceRepo.countStudentsFromDatabase(
                name, schoolId, classId, tourId, enrolled, groupColumn, hasRosterStudentIdColumn, hasProfileImageUrlColumn);
        List<StudentImageSearchResponse.StudentImageHit> hits = searchSourceRepo.searchStudentsFromDatabase(
                name, schoolId, classId, tourId, enrolled, page, size,
                hasRosterStudentIdColumn, hasProfileImageUrlColumn, hasProfileImageDocumentMetadataIdColumn,
                groupColumn);

        return new StudentImageSearchResponse(total, hits);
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
        MediaSearchResponse databaseResponse = searchMediaFromDatabase(
                studentName, studentId, tourId, schoolId, approved, effectiveThreshold, page, normalizedSize);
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
        boolean hasRosterStudentIdColumn = searchSourceRepo.hasColumn("public", "booking_roster_students", "student_id");

        long total = searchSourceRepo.countMediaFromDatabase(
                studentName, studentId, tourId, schoolId, approved, matchThreshold, hasRosterStudentIdColumn);
        List<MediaSearchResponse.MediaHit> hits = searchSourceRepo.searchMediaFromDatabase(
                studentName, studentId, tourId, schoolId, approved, matchThreshold, page, size,
                hasRosterStudentIdColumn,
                documentMetadataId -> mediaUrl(documentMetadataId, null));

        return new MediaSearchResponse(total, hits);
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

    private List<String> stringList(Object value) {
        if (value instanceof List<?> list) {
            return list.stream().map(String::valueOf).toList();
        }
        return value == null ? List.of() : List.of(String.valueOf(value));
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
}
