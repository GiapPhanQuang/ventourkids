package com.ventourkids.features.search.service;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.StringReader;

@Component
@ConditionalOnProperty(name = "elasticsearch.enabled", havingValue = "true")
public class ElasticsearchIndexInitializer {
    private static final Logger log = LoggerFactory.getLogger(ElasticsearchIndexInitializer.class);

    private final ElasticsearchClient client;
    private final String studentsIndex;
    private final String faceSamplesIndex;
    private final String mediaIndex;
    private final String tourPackagesIndex;

    public ElasticsearchIndexInitializer(
            ElasticsearchClient client,
            @Value("${elasticsearch.indexes.students:ventourkids-students}") String studentsIndex,
            @Value("${elasticsearch.indexes.face-samples:ventourkids-face-samples}") String faceSamplesIndex,
            @Value("${elasticsearch.indexes.media:ventourkids-media}") String mediaIndex,
            @Value("${elasticsearch.indexes.tour-packages:ventourkids-tour-packages}") String tourPackagesIndex) {
        this.client = client;
        this.studentsIndex = studentsIndex;
        this.faceSamplesIndex = faceSamplesIndex;
        this.mediaIndex = mediaIndex;
        this.tourPackagesIndex = tourPackagesIndex;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void initializeIndexes() {
        logClusterHealth();
        createIfMissing(studentsIndex, studentsMapping());
        createIfMissing(faceSamplesIndex, faceSamplesMapping());
        createIfMissing(mediaIndex, mediaMapping());
        createIfMissing(tourPackagesIndex, tourPackagesMapping());
        tuneSingleNodeReplicas(studentsIndex, faceSamplesIndex, mediaIndex, tourPackagesIndex);
    }

    private void logClusterHealth() {
        try {
            var health = client.cluster().health();
            log.info("Elasticsearch cluster health: status={}, nodes={}, activeShards={}",
                    health.status(), health.numberOfNodes(), health.activeShards());
        } catch (IOException | RuntimeException exception) {
            log.error("Elasticsearch is enabled but unreachable at startup: {}", exception.getMessage(), exception);
        }
    }

    private void tuneSingleNodeReplicas(String... indices) {
        for (String index : indices) {
            try {
                client.indices().putSettings(settings -> settings
                        .index(index)
                        .settings(s -> s.numberOfReplicas("0")));
                log.info("Elasticsearch index {} replicas set to 0 (single-node)", index);
            } catch (IOException | RuntimeException exception) {
                log.warn("Unable to tune replicas for Elasticsearch index {}: {}", index, exception.getMessage());
            }
        }
    }

    private void createIfMissing(String index, String mappingJson) {
        try {
            boolean exists = client.indices().exists(e -> e.index(index)).value();
            if (!exists) {
                client.indices().create(c -> c.index(index).withJson(new StringReader(mappingJson)));
                log.info("Created Elasticsearch index {}", index);
            }
        } catch (IOException | RuntimeException exception) {
            log.warn("Unable to initialize Elasticsearch index {}: {}", index, exception.getMessage());
        }
    }

    private String analysis() {
        return """
                "settings": {
                  "index": {
                    "number_of_replicas": 0
                  },
                  "analysis": {
                    "analyzer": {
                      "vietnamese_analyzer": {
                        "type": "custom",
                        "tokenizer": "standard",
                        "filter": ["lowercase", "asciifolding", "vietnamese_stop"]
                      }
                    },
                    "filter": {
                      "vietnamese_stop": {
                        "type": "stop",
                        "stopwords": ["cua", "va", "la", "cac", "mot", "co", "trong"]
                      }
                    }
                  }
                }
                """;
    }

    private String studentsMapping() {
        return """
                {
                  %s,
                  "mappings": {
                    "properties": {
                      "studentId": {"type": "keyword"},
                      "schoolId": {"type": "keyword"},
                      "classId": {"type": "keyword"},
                      "tourId": {"type": "keyword"},
                      "fullName": {"type": "text", "analyzer": "vietnamese_analyzer", "fields": {"keyword": {"type": "keyword"}}},
                      "displayName": {"type": "text", "analyzer": "vietnamese_analyzer"},
                      "grade": {"type": "keyword"},
                      "faceEnrollmentStatus": {"type": "keyword"},
                      "primaryFaceImageUrl": {"type": "keyword", "index": false},
                      "profileImageDocumentMetadataId": {"type": "keyword"},
                      "updatedAt": {"type": "date"}
                    }
                  }
                }
                """.formatted(analysis());
    }

    private String faceSamplesMapping() {
        return """
                {
                  %s,
                  "mappings": {
                    "properties": {
                      "sampleId": {"type": "keyword"},
                      "studentId": {"type": "keyword"},
                      "schoolId": {"type": "keyword"},
                      "tourId": {"type": "keyword"},
                      "studentName": {"type": "text", "analyzer": "vietnamese_analyzer"},
                      "imageUrl": {"type": "keyword", "index": false},
                      "qualityScore": {"type": "float"},
                      "accepted": {"type": "boolean"},
                      "capturedAt": {"type": "date"},
                      "checkpointId": {"type": "keyword"},
                      "attendanceResult": {"type": "keyword"}
                    }
                  }
                }
                """.formatted(analysis());
    }

    private String mediaMapping() {
        return """
                {
                  %s,
                  "mappings": {
                    "properties": {
                      "mediaId": {"type": "keyword"},
                      "tourId": {"type": "keyword"},
                      "schoolId": {"type": "keyword"},
                      "groupId": {"type": "keyword"},
                      "uploadedBy": {"type": "keyword"},
                      "uploaderRole": {"type": "keyword"},
                      "mediaType": {"type": "keyword"},
                      "fileUrl": {"type": "keyword", "index": false},
                      "thumbnailUrl": {"type": "keyword", "index": false},
                      "caption": {"type": "text", "analyzer": "vietnamese_analyzer"},
                      "taggedStudents": {"type": "keyword"},
                      "taggedStudentNames": {"type": "text", "analyzer": "vietnamese_analyzer"},
                      "moderationStatus": {"type": "keyword"},
                      "takenAt": {"type": "date"},
                      "checkpoint": {"type": "keyword"},
                      "visibilityScope": {"type": "keyword"}
                    }
                  }
                }
                """.formatted(analysis());
    }

    private String tourPackagesMapping() {
        return """
                {
                  %s,
                  "mappings": {
                    "properties": {
                      "tourPackageId": {"type": "keyword"},
                      "name": {"type": "text", "analyzer": "vietnamese_analyzer", "fields": {"keyword": {"type": "keyword"}}},
                      "nameSearch": {"type": "text", "analyzer": "standard"},
                      "targetGrade": {"type": "keyword"},
                      "description": {"type": "text", "analyzer": "vietnamese_analyzer"},
                      "durationDays": {"type": "integer"},
                      "minCapacity": {"type": "integer"},
                      "maxCapacity": {"type": "integer"},
                      "basePrice": {"type": "scaled_float", "scaling_factor": 100},
                      "status": {"type": "keyword"},
                      "destinationNames": {"type": "text", "analyzer": "vietnamese_analyzer", "fields": {"keyword": {"type": "keyword"}}},
                      "tagNames": {"type": "keyword"},
                      "activityNames": {"type": "text", "analyzer": "vietnamese_analyzer"},
                      "updatedAt": {"type": "date"}
                    }
                  }
                }
                """.formatted(analysis());
    }
}
