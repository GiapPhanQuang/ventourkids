package com.ventourkids.features.search.service;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit test cho {@link ElasticsearchSyncService} — bộ đồng bộ ES chỉ chạy khi client bật;
 * khi ES tắt hoặc event không có handler thì bỏ qua an toàn (không chạm DB/ES).
 */
@ExtendWith(MockitoExtension.class)
class ElasticsearchSyncServiceTest {

    @Mock
    private ObjectProvider<ElasticsearchClient> clientProvider;
    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private ElasticsearchClient elasticsearchClient;

    private ElasticsearchSyncService newService() {
        return new ElasticsearchSyncService(
                clientProvider, jdbcTemplate, "ventourkids-students", "ventourkids-media");
    }

    @Test
    void handleSyncEventSkipsWhenElasticsearchDisabled() {
        when(clientProvider.getIfAvailable()).thenReturn(null);
        ElasticsearchSyncService service = newService();

        service.handleSyncEvent("FACE_ENROLLMENT_SAVED", Map.of("studentId", UUID.randomUUID().toString()));

        verifyNoInteractions(jdbcTemplate);
    }

    @Test
    void relayOutboxIsNoOp() {
        when(clientProvider.getIfAvailable()).thenReturn(null);
        ElasticsearchSyncService service = newService();

        assertThatCode(service::relayOutbox).doesNotThrowAnyException();
        verifyNoInteractions(jdbcTemplate);
    }

    @Test
    void handleSyncEventIgnoresUnknownEventType() {
        when(clientProvider.getIfAvailable()).thenReturn(elasticsearchClient);
        ElasticsearchSyncService service = newService();

        service.handleSyncEvent("SOMETHING_UNMAPPED", Map.of());

        verifyNoInteractions(jdbcTemplate, elasticsearchClient);
    }
}
