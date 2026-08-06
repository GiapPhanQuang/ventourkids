package com.ventourkids.features.parent.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.facevector.service.FaceVectorService;
import com.ventourkids.features.authorization.service.AuthorizationRecordService;
import com.ventourkids.features.media.service.MediaStorageService;
import com.ventourkids.features.retention.service.MediaRetentionStatusService;
import com.ventourkids.features.roster.service.StudentIdentityService;
import com.ventourkids.features.search.service.StudentImageSearchService;
import com.ventourkids.features.tracking.service.CheckpointProgressService;
import com.ventourkids.integration.kafka.KafkaEventPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * Unit test cho {@link ParentChildService} — mọi endpoint đọc của phụ huynh phải giải được profile
 * PARENT trước; tài khoản không phải phụ huynh bị chặn với PAR-014 (không lộ dữ liệu con/chuyến).
 */
@ExtendWith(MockitoExtension.class)
class ParentChildServiceTest {

    @Mock private JdbcTemplate jdbcTemplate;
    @Mock private KafkaEventPublisher kafkaEventPublisher;
    @Mock private FaceVectorService faceVectorService;
    @Mock private AuthorizationRecordService authorizationRecordService;
    @Mock private StudentImageSearchService studentImageSearchService;
    @Mock private MediaStorageService mediaStorageService;
    @Mock private StudentIdentityService studentIdentityService;
    @Mock private ParentTripLinkService parentTripLinkService;
    @Mock private CheckpointProgressService checkpointProgressService;
    @Mock private MediaRetentionStatusService mediaRetentionStatusService;

    private ParentChildService service;

    private final UUID parentId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new ParentChildService(
                jdbcTemplate, new ObjectMapper(), kafkaEventPublisher, faceVectorService,
                authorizationRecordService, studentImageSearchService, mediaStorageService,
                studentIdentityService, parentTripLinkService, checkpointProgressService,
                mediaRetentionStatusService);
    }

    private void stubNoParentProfile() {
        when(jdbcTemplate.queryForObject(anyString(), any(RowMapper.class), any()))
                .thenThrow(new EmptyResultDataAccessException(1));
    }

    @Test
    void searchChildrenRejectsAccountWithoutParentProfile() {
        stubNoParentProfile();

        assertThatThrownBy(() -> service.searchChildren(parentId, null, null, null, 10))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Parent profile not found for account");
    }

    @Test
    void getLinkedChildrenRejectsAccountWithoutParentProfile() {
        stubNoParentProfile();

        assertThatThrownBy(() -> service.getLinkedChildren(parentId))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Parent profile not found for account");
    }

    @Test
    void getChildProfileRejectsAccountWithoutParentProfile() {
        stubNoParentProfile();

        assertThatThrownBy(() -> service.getChildProfile(parentId, UUID.randomUUID()))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Parent profile not found for account");
    }
}
