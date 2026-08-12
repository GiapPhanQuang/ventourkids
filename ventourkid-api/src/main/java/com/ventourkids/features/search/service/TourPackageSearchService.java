package com.ventourkids.features.search.service;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.core.BulkRequest;
import co.elastic.clients.elasticsearch.core.BulkResponse;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import co.elastic.clients.json.JsonData;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.search.dto.TourPackageSearchReindexResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
public class TourPackageSearchService {
    private final ElasticsearchClient client;
    private final JdbcTemplate jdbcTemplate;
    private final String tourPackagesIndex;
    private final AtomicBoolean tourPackagesIndexWarm = new AtomicBoolean(false);

    public TourPackageSearchService(
            ObjectProvider<ElasticsearchClient> clientProvider,
            JdbcTemplate jdbcTemplate,
            @Value("${elasticsearch.indexes.tour-packages:ventourkids-tour-packages}") String tourPackagesIndex) {
        this.client = clientProvider.getIfAvailable();
        this.jdbcTemplate = jdbcTemplate;
        this.tourPackagesIndex = tourPackagesIndex;
    }

    public List<UUID> searchPublishedPackageIds(
            String targetGrade,
            Integer durationDays,
            String destinationName,
            String tag,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            String keyword,
            int size) {
        if (client == null) {
            return null;
        }
        try {
            ensureTourPackagesIndexWarm();
            SearchResponse<Map> response = client.search(s -> s
                            .index(tourPackagesIndex)
                            .size(Math.max(1, Math.min(500, size)))
                            .query(q -> q.bool(b -> {
                                b.filter(f -> f.term(t -> t.field("status").value("PUBLISHED")));
                                if (StringUtils.hasText(targetGrade)) {
                                    b.filter(f -> f.term(t -> t.field("targetGrade").value(targetGrade.trim())));
                                }
                                if (durationDays != null) {
                                    b.filter(f -> f.term(t -> t.field("durationDays").value(durationDays)));
                                }
                                if (StringUtils.hasText(tag)) {
                                    b.filter(f -> f.term(t -> t.field("tagNames").value(tag.trim())));
                                }
                                if (minPrice != null || maxPrice != null) {
                                    b.filter(f -> f.range(r -> {
                                        r.field("basePrice");
                                        if (minPrice != null) {
                                            r.gte(JsonData.of(minPrice));
                                        }
                                        if (maxPrice != null) {
                                            r.lte(JsonData.of(maxPrice));
                                        }
                                        return r;
                                    }));
                                }
                                if (StringUtils.hasText(destinationName)) {
                                    b.must(m -> m.match(mm -> mm
                                            .field("destinationNames")
                                            .query(destinationName.trim())
                                            .fuzziness("AUTO")));
                                }
                                if (StringUtils.hasText(keyword)) {
                                    String normalizedKeyword = normalizeForSearch(keyword);
                                    b.must(m -> m.bool(nameQuery -> {
                                        nameQuery.should(should -> should.matchPhrasePrefix(match -> match
                                                .field("name")
                                                .query(keyword.trim())
                                                .boost(8.0f)));
                                        nameQuery.should(should -> should.match(match -> match
                                                .field("name")
                                                .query(keyword.trim())
                                                .operator(co.elastic.clients.elasticsearch._types.query_dsl.Operator.And)
                                                .boost(5.0f)));
                                        if (StringUtils.hasText(normalizedKeyword)) {
                                            nameQuery.should(should -> should.matchPhrasePrefix(match -> match
                                                    .field("nameSearch")
                                                    .query(normalizedKeyword)
                                                    .boost(7.0f)));
                                            nameQuery.should(should -> should.match(match -> match
                                                    .field("nameSearch")
                                                    .query(normalizedKeyword)
                                                    .operator(co.elastic.clients.elasticsearch._types.query_dsl.Operator.And)
                                                    .boost(6.0f)));
                                            if (normalizedKeyword.length() >= 4) {
                                                nameQuery.should(should -> should.match(match -> match
                                                        .field("nameSearch")
                                                        .query(normalizedKeyword)
                                                        .operator(co.elastic.clients.elasticsearch._types.query_dsl.Operator.And)
                                                        .fuzziness("AUTO")
                                                        .prefixLength(2)
                                                        .boost(3.0f)));
                                            }
                                        }
                                        nameQuery.minimumShouldMatch("1");
                                        return nameQuery;
                                    }));
                                }
                                if (!StringUtils.hasText(destinationName) && !StringUtils.hasText(keyword)) {
                                    b.must(m -> m.matchAll(ma -> ma));
                                }
                                return b;
                            }))
                            .sort(sort -> sort.score(sc -> sc.order(co.elastic.clients.elasticsearch._types.SortOrder.Desc)))
                            .sort(sort -> sort.field(f -> f.field("name.keyword").order(co.elastic.clients.elasticsearch._types.SortOrder.Asc))),
                    Map.class);
            return response.hits().hits().stream()
                    .map(hit -> hit.source() == null ? null : hit.source().get("tourPackageId"))
                    .filter(value -> value != null)
                    .map(value -> UUID.fromString(String.valueOf(value)))
                    .toList();
        } catch (IOException | RuntimeException exception) {
            return null;
        }
    }

    private void ensureTourPackagesIndexWarm() throws IOException {
        if (tourPackagesIndexWarm.get()) {
            return;
        }
        long indexedCount = client.count(count -> count.index(tourPackagesIndex)).count();
        if ((indexedCount == 0 || hasDocumentsMissingNameSearch()) && countPublishedTourPackagesInDatabase() > 0) {
            reindexPublishedTourPackages();
        }
        tourPackagesIndexWarm.set(true);
    }

    private boolean hasDocumentsMissingNameSearch() throws IOException {
        long missingCount = client.count(count -> count
                .index(tourPackagesIndex)
                .query(query -> query.bool(bool -> bool
                        .mustNot(not -> not.exists(exists -> exists.field("nameSearch"))))))
                .count();
        return missingCount > 0;
    }

    private long countPublishedTourPackagesInDatabase() {
        Long count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM tour_packages
                WHERE status = 'PUBLISHED'
                """, Long.class);
        return count == null ? 0L : count;
    }

    public TourPackageSearchReindexResponse reindexPublishedTourPackages() {
        requireElasticsearch();
        clearTourPackagesIndex();

        long indexed = 0;
        long failed = 0;
        int pending = 0;
        BulkRequest.Builder bulk = new BulkRequest.Builder();
        List<Map<String, Object>> documents = tourPackageDocuments();

        for (Map<String, Object> document : documents) {
            String packageId = String.valueOf(document.get("tourPackageId"));
            if (!StringUtils.hasText(packageId)) {
                failed++;
                continue;
            }
            bulk.operations(operation -> operation.index(index -> index
                    .index(tourPackagesIndex)
                    .id(packageId)
                    .document(document)));
            pending++;

            if (pending >= 500) {
                long[] result = flushBulk(bulk);
                indexed += result[0];
                failed += result[1];
                bulk = new BulkRequest.Builder();
                pending = 0;
            }
        }

        if (pending > 0) {
            long[] result = flushBulk(bulk);
            indexed += result[0];
            failed += result[1];
        }

        try {
            client.indices().refresh(refresh -> refresh.index(tourPackagesIndex));
        } catch (IOException | RuntimeException exception) {
            throw new AppException("ES-004", "Unable to refresh Elasticsearch tour package index", HttpStatus.SERVICE_UNAVAILABLE);
        }

        return new TourPackageSearchReindexResponse(tourPackagesIndex, indexed, failed);
    }

    private void clearTourPackagesIndex() {
        try {
            boolean exists = client.indices().exists(existsRequest -> existsRequest.index(tourPackagesIndex)).value();
            if (exists) {
                client.deleteByQuery(delete -> delete
                        .index(tourPackagesIndex)
                        .query(query -> query.matchAll(matchAll -> matchAll))
                        .refresh(true));
            }
        } catch (IOException | RuntimeException exception) {
            throw new AppException("ES-004", "Unable to clear Elasticsearch tour package index", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    private long[] flushBulk(BulkRequest.Builder bulk) {
        try {
            BulkResponse response = client.bulk(bulk.build());
            long failed = response.items().stream()
                    .filter(item -> item.error() != null)
                    .count();
            return new long[]{response.items().size() - failed, failed};
        } catch (IOException | RuntimeException exception) {
            throw new AppException("ES-004", "Unable to index Elasticsearch tour package documents", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    private List<Map<String, Object>> tourPackageDocuments() {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT id,
                       name,
                       target_grade,
                       description,
                       duration_days,
                       min_capacity,
                       max_capacity,
                       base_price,
                       status,
                       tags,
                       updated_at
                FROM tour_packages
                WHERE status = 'PUBLISHED'
                ORDER BY name ASC
                """);
        return rows.stream().map(this::toDocument).toList();
    }

    private Map<String, Object> toDocument(Map<String, Object> row) {
        UUID tourPackageId = (UUID) row.get("id");
        Map<String, Object> doc = new LinkedHashMap<>();
        doc.put("tourPackageId", tourPackageId.toString());
        doc.put("name", row.get("name"));
        doc.put("nameSearch", normalizeForSearch(row.get("name")));
        doc.put("targetGrade", row.get("target_grade"));
        doc.put("description", row.get("description"));
        doc.put("durationDays", row.get("duration_days"));
        doc.put("minCapacity", row.get("min_capacity"));
        doc.put("maxCapacity", row.get("max_capacity"));
        doc.put("basePrice", row.get("base_price"));
        doc.put("status", row.get("status"));
        doc.put("tagNames", stringList(row.get("tags")));
        Timestamp updatedAt = (Timestamp) row.get("updated_at");
        doc.put("updatedAt", updatedAt == null ? Instant.now().toString() : updatedAt.toInstant().toString());
        doc.put("destinationNames", jdbcTemplate.queryForList("""
                SELECT DISTINCT d.destination_name
                FROM tour_package_itinerary_item tpi
                JOIN activity_templates a ON a.id = tpi.activity_id
                JOIN destinations d ON d.id = a.destination_id
                WHERE tpi.tour_package_id = ?
                  AND tpi.activity_id IS NOT NULL
                ORDER BY d.destination_name
                """, String.class, tourPackageId));
        doc.put("activityNames", jdbcTemplate.queryForList("""
                SELECT DISTINCT a.name
                FROM tour_package_itinerary_item tpi
                JOIN activity_templates a ON a.id = tpi.activity_id
                WHERE tpi.tour_package_id = ?
                  AND tpi.activity_id IS NOT NULL
                ORDER BY a.name
                """, String.class, tourPackageId));
        return doc;
    }

    private List<String> stringList(Object value) {
        if (value == null) {
            return List.of();
        }
        if (value instanceof java.sql.Array array) {
            try {
                Object raw = array.getArray();
                if (raw instanceof String[] strings) {
                    return List.of(strings);
                }
                if (raw instanceof Object[] objects) {
                    return java.util.Arrays.stream(objects).map(String::valueOf).toList();
                }
            } catch (java.sql.SQLException ignored) {
                return List.of();
            }
        }
        if (value instanceof String[] strings) {
            return List.of(strings);
        }
        return List.of(String.valueOf(value));
    }

    private String normalizeForSearch(Object value) {
        if (value == null) {
            return "";
        }
        String text = String.valueOf(value).toLowerCase(Locale.ROOT).replace('đ', 'd');
        return Normalizer.normalize(text, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replaceAll("[^a-z0-9]+", " ")
                .trim();
    }

    private void requireElasticsearch() {
        if (client == null) {
            throw new AppException("ES-000", "Elasticsearch is disabled", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }
}
