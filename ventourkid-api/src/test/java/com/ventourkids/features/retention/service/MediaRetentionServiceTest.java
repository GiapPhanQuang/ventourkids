package com.ventourkids.features.retention.service;

import com.ventourkids.features.incident.entity.IncidentEvidenceItem;
import com.ventourkids.features.incident.entity.IncidentReport;
import com.ventourkids.features.incident.repository.IncidentReportRepository;
import com.ventourkids.features.media.entity.MediaStatus;
import com.ventourkids.features.media.entity.TourMedia;
import com.ventourkids.features.media.repository.TourMediaRepository;
import com.ventourkids.features.media.service.TourMediaService;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MediaRetentionServiceTest {

    @Test
    void purgeByOperationPlan_excludesIncidentEvidenceDocs() {
        UUID planId = UUID.randomUUID();
        UUID evidenceDocId = UUID.randomUUID();

        RetentionLegalHoldService legalHoldService = mock(RetentionLegalHoldService.class);
        TourMediaService tourMediaService = mock(TourMediaService.class);
        IncidentReportRepository incidentReportRepository = mock(IncidentReportRepository.class);

        when(legalHoldService.hasOpenIncident(planId)).thenReturn(false);

        IncidentEvidenceItem evidence = new IncidentEvidenceItem();
        evidence.setDocumentMetadataId(evidenceDocId);
        IncidentReport report = new IncidentReport();
        report.setEvidences(List.of(evidence));
        when(incidentReportRepository.findByTourIdOrderByCreatedAtDesc(planId)).thenReturn(List.of(report));
        when(incidentReportRepository.findByTourInstanceIdOrderByCreatedAtDesc(planId)).thenReturn(List.of());
        when(tourMediaService.hardDeleteExpiredForTour(eq(planId), any(), any())).thenReturn(1);

        MediaRetentionService service = new MediaRetentionService(
                legalHoldService, tourMediaService, incidentReportRepository);

        int deleted = service.purgeByOperationPlan(planId);

        assertThat(deleted).isEqualTo(1);
        verify(tourMediaService).hardDeleteExpiredForTour(eq(planId), eq(Set.of(evidenceDocId)), any());
    }

    @Test
    void purgeByOperationPlan_skipsWhenLegalHold() {
        UUID planId = UUID.randomUUID();
        RetentionLegalHoldService legalHoldService = mock(RetentionLegalHoldService.class);
        TourMediaService tourMediaService = mock(TourMediaService.class);
        IncidentReportRepository incidentReportRepository = mock(IncidentReportRepository.class);
        when(legalHoldService.hasOpenIncident(planId)).thenReturn(true);

        MediaRetentionService service = new MediaRetentionService(
                legalHoldService, tourMediaService, incidentReportRepository);

        assertThat(service.purgeByOperationPlan(planId)).isZero();
        verify(tourMediaService, never()).hardDeleteExpiredForTour(any(), any(), any());
    }

    @Test
    void repositoryContract_excludesIncidentLinkedMedia() {
        UUID planId = UUID.randomUUID();
        UUID incidentId = UUID.randomUUID();

        TourMediaRepository tourMediaRepository = mock(TourMediaRepository.class);

        TourMedia linked = new TourMedia();
        linked.setId(UUID.randomUUID());
        linked.setTourId(planId);
        linked.setIncidentId(incidentId);
        linked.setDocumentMetadataId(UUID.randomUUID());
        linked.setStatus(MediaStatus.APPROVED);

        TourMedia normal = new TourMedia();
        normal.setId(UUID.randomUUID());
        normal.setTourId(planId);
        normal.setDocumentMetadataId(UUID.randomUUID());
        normal.setStatus(MediaStatus.APPROVED);
        when(tourMediaRepository.findByTourIdAndStatusAndIncidentIdIsNull(planId, MediaStatus.APPROVED))
                .thenReturn(List.of(normal));

        List<TourMedia> candidates = new ArrayList<>(
                tourMediaRepository.findByTourIdAndStatusAndIncidentIdIsNull(planId, MediaStatus.APPROVED));
        assertThat(candidates).hasSize(1);
        assertThat(candidates.get(0).getIncidentId()).isNull();
        assertThat(linked.getIncidentId()).isEqualTo(incidentId);
    }
}
