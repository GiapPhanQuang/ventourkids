package com.ventourkids.features.search.service;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import com.ventourkids.features.search.repository.SearchSourceJdbcRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ElasticsearchSyncService {
    private static final Logger log = LoggerFactory.getLogger(ElasticsearchSyncService.class);

    private final ElasticsearchClient client;
    private final SearchSourceJdbcRepository searchSourceRepo;
    private final String studentsIndex;
    private final String mediaIndex;
    private final String tourPackagesIndex;

    public ElasticsearchSyncService(
            ObjectProvider<ElasticsearchClient> clientProvider,
            SearchSourceJdbcRepository searchSourceRepo,
            @Value("${elasticsearch.indexes.students:ventourkids-students}") String studentsIndex,
            @Value("${elasticsearch.indexes.media:ventourkids-media}") String mediaIndex,
            @Value("${elasticsearch.indexes.tour-packages:ventourkids-tour-packages}") String tourPackagesIndex) {
        this.client = clientProvider.getIfAvailable();
        this.searchSourceRepo = searchSourceRepo;
        this.studentsIndex = studentsIndex;
        this.mediaIndex = mediaIndex;
        this.tourPackagesIndex = tourPackagesIndex;
    }

    /**
     * Legacy PG outbox table {@code elasticsearch_sync_outbox} was dropped.
     * Producers now call this service directly or publish a Kafka sync event.
     * Kept as a no-op scheduled method so existing config keys remain harmless.
     */
    @Scheduled(fixedDelayString = "${elasticsearch.outbox.fixed-delay-ms:5000}")
    public void relayOutbox() {
        // no-op — outbox table removed in schema refactor
    }

    public void handleSyncEvent(String eventType, Map<String, Object> payload) {
        if (client == null) {
            log.debug("Elasticsearch disabled, skip {}", eventType);
            return;
        }
        try {
            switch (eventType) {
                case "FACE_ENROLLMENT_SAVED", "ROSTER_IMPORTED", "CONSENT_FACE_REVOKED" -> upsertStudent(payload);
                case "MEDIA_APPROVED" -> upsertMedia(payload);
                case "MEDIA_REJECTED", "MEDIA_HIDDEN", "MEDIA_DELETED_BY_POLICY" -> deleteMedia(payload);
                case "TOUR_PACKAGE_CREATED", "TOUR_PACKAGE_UPDATED", "TOUR_PACKAGE_PUBLISHED",
                        "TOUR_PACKAGE_STATUS_CHANGED" -> syncTourPackage(payload);
                default -> log.debug("No Elasticsearch handler for {}", eventType);
            }
        } catch (IOException exception) {
            log.error(
                    "Elasticsearch sync I/O failed for eventType={} entityId={}: {}",
                    eventType,
                    entityId(payload),
                    exception.getMessage(),
                    exception);
        } catch (RuntimeException exception) {
            log.error(
                    "Elasticsearch sync failed for eventType={} entityId={}: {}",
                    eventType,
                    entityId(payload),
                    exception.getMessage(),
                    exception);
        }
    }

    private void upsertStudent(Map<String, Object> payload) throws IOException {
        UUID studentId = uuid(payload.get("studentId"));
        if (studentId == null) {
            return;
        }
        boolean hasRosterStudentIdColumn = searchSourceRepo.hasColumn("public", "booking_roster_students", "student_id");
        boolean hasProfileImageUrlColumn = searchSourceRepo.hasColumn("public", "booking_roster_students", "profile_image_url");
        String groupColumn = searchSourceRepo.rosterGroupColumn();
        Map<String, Object> doc;
        try {
            doc = searchSourceRepo.findStudentForIndex(
                    studentId, hasRosterStudentIdColumn, hasProfileImageUrlColumn, groupColumn);
        } catch (EmptyResultDataAccessException exception) {
            log.debug("Skip student Elasticsearch sync; roster row not found for {}", studentId);
            return;
        }
        if (doc == null) {
            return;
        }
        client.index(i -> i.index(studentsIndex).id(studentId.toString()).document(doc));
    }

    private void upsertMedia(Map<String, Object> payload) throws IOException {
        UUID mediaId = uuid(payload.get("mediaId"));
        if (mediaId == null) {
            return;
        }
        Map<String, Object> doc;
        try {
            doc = searchSourceRepo.findMediaForIndex(mediaId);
        } catch (EmptyResultDataAccessException exception) {
            log.debug("Skip media Elasticsearch sync; media row not found for {}", mediaId);
            return;
        }
        if (doc == null) {
            return;
        }
        List<Map<String, Object>> matches = searchSourceRepo.findMediaFaceMatches(mediaId);
        doc.put("taggedStudents", matches.stream()
                .map(row -> row.get("student_id"))
                .filter(value -> value != null)
                .map(String::valueOf)
                .toList());
        doc.put("taggedStudentNames", matches.stream()
                .map(row -> row.get("student_display_name"))
                .filter(value -> value != null)
                .map(String::valueOf)
                .toList());
        client.index(i -> i.index(mediaIndex).id(mediaId.toString()).document(doc));
    }

    private void deleteMedia(Map<String, Object> payload) throws IOException {
        UUID mediaId = uuid(payload.get("mediaId"));
        if (mediaId == null) {
            return;
        }
        boolean exists = client.exists(e -> e.index(mediaIndex).id(mediaId.toString())).value();
        if (exists) {
            client.delete(d -> d.index(mediaIndex).id(mediaId.toString()));
        }
    }

    private void syncTourPackage(Map<String, Object> payload) throws IOException {
        UUID tourPackageId = uuid(payload.get("tourPackageId"));
        if (tourPackageId == null) {
            return;
        }
        Map<String, Object> doc = searchSourceRepo.findTourPackageForIndex(tourPackageId);
        if (doc == null || !"PUBLISHED".equals(doc.get("status"))) {
            deleteTourPackage(tourPackageId);
            return;
        }
        client.index(i -> i.index(tourPackagesIndex).id(tourPackageId.toString()).document(doc));
    }

    private void deleteTourPackage(UUID tourPackageId) throws IOException {
        boolean exists = client.exists(e -> e.index(tourPackagesIndex).id(tourPackageId.toString())).value();
        if (exists) {
            client.delete(d -> d.index(tourPackagesIndex).id(tourPackageId.toString()));
        }
    }

    private UUID uuid(Object value) {
        return value == null ? null : UUID.fromString(String.valueOf(value));
    }

    private String entityId(Map<String, Object> payload) {
        if (payload == null || payload.isEmpty()) {
            return "n/a";
        }
        Object id = payload.get("mediaId");
        if (id == null) {
            id = payload.get("studentId");
        }
        if (id == null) {
            id = payload.get("tourPackageId");
        }
        return id == null ? payload.keySet().toString() : String.valueOf(id);
    }
}
