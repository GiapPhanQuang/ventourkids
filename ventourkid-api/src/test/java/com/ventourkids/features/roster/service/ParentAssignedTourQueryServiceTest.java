package com.ventourkids.features.roster.service;

import com.ventourkids.features.identity.entity.ParentProfile;
import com.ventourkids.features.identity.repository.ParentProfileRepository;
import com.ventourkids.features.roster.entity.ParentChildLink;
import com.ventourkids.features.roster.entity.StudentTourAssignment;
import com.ventourkids.features.roster.repository.ParentChildLinkRepository;
import com.ventourkids.features.roster.repository.StudentTourAssignmentRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ParentAssignedTourQueryServiceTest {

    @Mock
    private ParentProfileRepository parentProfileRepository;

    @Mock
    private ParentChildLinkRepository parentChildLinkRepository;

    @Mock
    private StudentTourAssignmentRepository studentTourAssignmentRepository;

    @InjectMocks
    private ParentAssignedTourQueryService service;

    @Test
    void listForAccount_returnsScopedAssignments() {
        UUID accountId = UUID.randomUUID();
        UUID parentProfileId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();

        ParentProfile parentProfile = new ParentProfile();
        parentProfile.setId(parentProfileId);

        ParentChildLink link = new ParentChildLink();
        link.setParentProfileId(parentProfileId);
        link.setStudentId(studentId);
        link.setStudentDisplayName("Bé An");
        link.setStatus("VERIFIED");

        StudentTourAssignment assignment = new StudentTourAssignment();
        assignment.setStudentId(studentId);
        assignment.setTourId(UUID.randomUUID());
        assignment.setTourName("Tour Đà Lạt");
        assignment.setStatus("SCHEDULED");
        assignment.setTourStartDate(LocalDate.of(2026, 8, 1));

        when(parentProfileRepository.findByAccount_Id(accountId)).thenReturn(Optional.of(parentProfile));
        when(parentChildLinkRepository.findByParentProfileIdAndStatus(parentProfileId, "VERIFIED"))
                .thenReturn(List.of(link));
        when(studentTourAssignmentRepository.findByStudentIdIn(anyCollection())).thenReturn(List.of(assignment));

        Optional<ParentAssignedTourQueryService.ParentAssignedTourSummary> summary = service.listForAccount(accountId);

        assertTrue(summary.isPresent());
        assertEquals(1, summary.get().linkedChildCount());
        assertEquals(1, summary.get().assignedTours().size());
        assertEquals("Tour Đà Lạt", summary.get().assignedTours().get(0).tourName());
    }
}
