package com.ventourkids.features.search.service;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.core.BulkRequest;
import co.elastic.clients.elasticsearch.core.BulkResponse;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import co.elastic.clients.json.JsonData;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.search.dto.TourPackageSearchReindexResponse;
import com.ventourkids.features.search.repository.SearchSourceJdbcRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
public class TourPackageSearchService {
    private static final Logger log = LoggerFactory.getLogger(TourPackageSearchService.class);

    private final ElasticsearchClient client;
    private final SearchSourceJdbcRepository searchSourceRepo;
    private final String tourPackagesIndex;
    private final AtomicBoolean tourPackagesIndexWarm = new AtomicBoolean(false);

    public TourPackageSearchService(
            ObjectProvider<ElasticsearchClient> clientProvider,
            SearchSourceJdbcRepository searchSourceRepo,
            @Value("${elasticsearch.indexes.tour-packages:ventourkids-tour-packages}") String tourPackagesIndex) {
        this.client = clientProvider.getIfAvailable();
        this.searchSourceRepo = searchSourceRepo;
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
            log.warn("Tour package Elasticsearch search failed, falling back to PostgreSQL: {}", exception.getMessage());
            return null;
        }
    }

    private void ensureTourPackagesIndexWarm() throws IOException {
        if (tourPackagesIndexWarm.get()) {
            return;
        }
        long indexedCount = client.count(count -> count.index(tourPackagesIndex)).count();
        if ((indexedCount == 0 || hasDocumentsMissingNameSearch()) && searchSourceRepo.countPublishedTourPackages() > 0) {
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

    public TourPackageSearchReindexResponse reindexPublishedTourPackages() {
        requireElasticsearch();
        clearTourPackagesIndex();

        long indexed = 0;
        long failed = 0;
        int pending = 0;
        BulkRequest.Builder bulk = new BulkRequest.Builder();
        List<Map<String, Object>> documents = searchSourceRepo.findPublishedTourPackagesForIndex();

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
