package com.ventourkids.management.admin.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.service.AuditEventService;
import com.ventourkids.features.parent.service.InvitationExpiryJob;
import com.ventourkids.features.retention.service.PostTourRetentionJob;
import com.ventourkids.management.admin.dto.ManualJobRunHandleResponse;
import com.ventourkids.management.admin.repository.DevManualJobJdbcRepository;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DevManualJobServiceTest {

    @Mock private DeveloperModeService developerModeService;
    @Mock private PostTourRetentionJob postTourRetentionJob;
    @Mock private InvitationExpiryJob invitationExpiryJob;
    @Mock private AuditEventService auditEventService;
    @Mock private OperationPlanRepository operationPlanRepository;
    @Mock private DevManualJobJdbcRepository devManualJobJdbcRepository;

    @Test
    void startReturnsBeforeRetentionJobRuns() {
        List<Runnable> queued = new ArrayList<>();
        DevManualJobService service = service(queued::add);
        UUID actorId = UUID.randomUUID();

        ManualJobRunHandleResponse handle = service.start(actorId, "FACE_RETENTION", null);

        assertThat(handle.status()).isEqualTo(ManualJobRunHandleResponse.STARTED);
        assertThat(handle.jobs()).isEmpty();
        assertThat(queued).hasSize(1);
        verifyNoInteractions(postTourRetentionJob);

        when(postTourRetentionJob.runFaceRetention())
                .thenReturn(new PostTourRetentionJob.CategoryRunResult(1, 1));
        queued.get(0).run();

        ManualJobRunHandleResponse finished = service.getRun(handle.runId());
        assertThat(finished.status()).isEqualTo(ManualJobRunHandleResponse.SUCCEEDED);
        assertThat(finished.jobs()).hasSize(1);
        verify(postTourRetentionJob).runFaceRetention();
        verify(invitationExpiryJob, never()).expireOverdueWithStats();
    }

    @Test
    void startRejectsUnknownJobWithoutEnqueue() {
        List<Runnable> queued = new ArrayList<>();
        DevManualJobService service = service(queued::add);

        assertThatThrownBy(() -> service.start(UUID.randomUUID(), "NOT_A_JOB", null))
                .isInstanceOf(AppException.class)
                .satisfies(error -> assertThat(((AppException) error).getCode()).isEqualTo("DEV_JOB_UNKNOWN"));
        assertThat(queued).isEmpty();
        verifyNoInteractions(postTourRetentionJob);
    }

    private DevManualJobService service(Executor executor) {
        return new DevManualJobService(
                developerModeService,
                postTourRetentionJob,
                invitationExpiryJob,
                auditEventService,
                operationPlanRepository,
                devManualJobJdbcRepository,
                executor);
    }
}
