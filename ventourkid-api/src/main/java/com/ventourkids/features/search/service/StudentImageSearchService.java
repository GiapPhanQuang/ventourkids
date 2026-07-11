package com.ventourkids.features.search.service;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.search.dto.MediaSearchResponse;
import com.ventourkids.features.search.dto.StudentImageSearchResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class StudentImageSearchService {
    private final ElasticsearchClient client;
    private final String studentsIndex;
    private final String mediaIndex;

    public StudentImageSearchService(
            ObjectProvider<ElasticsearchClient> clientProvider,
            @Value("${elasticsearch.indexes.students:ventourkids-students}") String studentsIndex,
            @Value("${elasticsearch.indexes.media:ventourkids-media}") String mediaIndex) {
        this.client = clientProvider.getIfAvailable();
        this.studentsIndex = studentsIndex;
        this.mediaIndex = mediaIndex;
    }

    public StudentImageSearchResponse searchStudents(
            String name,
            UUID schoolId,
            UUID classId,
            UUID tourId,
            Boolean enrolled,
            int page,
            int size) {
        requireElasticsearch();
        requireQuery(name);
        int normalizedSize = normalizeSize(size);
        try {
            SearchResponse<Map> response = client.search(s -> s
                            .index(studentsIndex)
                            .from(Math.max(0, page) * normalizedSize)
                            .size(normalizedSize)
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
            throw new AppException("ES-001", "Elasticsearch student search is unavailable", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    public MediaSearchResponse searchMedia(
            String studentName,
            UUID tourId,
            UUID schoolId,
            Boolean approved,
            int page,
            int size) {
        requireElasticsearch();
        requireQuery(studentName);
        int normalizedSize = normalizeSize(size);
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
            throw new AppException("ES-002", "Elasticsearch media search is unavailable", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    private StudentImageSearchResponse.StudentImageHit toStudentHit(Map source, Double score) {
        return new StudentImageSearchResponse.StudentImageHit(
                uuid(source.get("studentId")),
                string(source.get("fullName")),
                string(source.get("grade")),
                string(source.get("faceEnrollmentStatus")),
                string(source.get("primaryFaceImageUrl")),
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
}
