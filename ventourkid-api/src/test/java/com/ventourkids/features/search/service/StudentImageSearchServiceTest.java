package com.ventourkids.features.search.service;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.media.service.MediaStorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link StudentImageSearchService} guard clauses — mã TC: SIS
 * (xem KTBMS-SEARCH-TDD-001 §3.1). Luồng ES/DB đầy đủ để integration test.
 */
class StudentImageSearchServiceTest {

    private ObjectProvider<ElasticsearchClient> clientProvider;
    private StudentImageSearchService service;

    @SuppressWarnings("unchecked")
    private StudentImageSearchService build(ElasticsearchClient client) {
        clientProvider = mock(ObjectProvider.class);
        when(clientProvider.getIfAvailable()).thenReturn(client);
        return new StudentImageSearchService(
                clientProvider,
                mock(JdbcTemplate.class),
                mock(MediaStorageService.class),
                "ventourkids-students",
                "ventourkids-media",
                new BigDecimal("0.72"));
    }

    @BeforeEach
    void setUp() {
        service = build(null); // ES disabled (client == null)
    }

    @Test
        // SIS-TC-002 — searchStudents với query rỗng → ES-003
    void searchStudentsRejectsBlankName() {
        AppException ex = assertThrows(AppException.class,
                () -> service.searchStudents("   ", null, null, null, null, 0, 20));
        assertEquals("ES-003", ex.getCode());
    }

    @Test
        // SIS-TC-001 — reindexStudents khi ES disabled → ES-000
    void reindexThrowsWhenElasticsearchDisabled() {
        AppException ex = assertThrows(AppException.class, () -> service.reindexStudents());
        assertEquals("ES-000", ex.getCode());
    }
}
