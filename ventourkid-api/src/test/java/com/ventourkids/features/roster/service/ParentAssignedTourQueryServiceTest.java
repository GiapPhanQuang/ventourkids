package com.ventourkids.features.roster.service;

import com.ventourkids.features.identity.entity.ParentProfile;
import com.ventourkids.features.identity.repository.ParentProfileRepository;
import com.ventourkids.features.roster.entity.ParentChildLink;
import com.ventourkids.features.roster.repository.ParentChildLinkRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ParentAssignedTourQueryServiceTest {

    @Mock
    private ParentProfileRepository parentProfileRepository;

    @Mock
    private ParentChildLinkRepository parentChildLinkRepository;

    @Mock
    private NamedParameterJdbcTemplate namedParameterJdbcTemplate;

    @InjectMocks
    private ParentAssignedTourQueryService service;

    @Test
    void listForAccount_returnsScopedAssignmentsFromBookingRoster() {
        UUID accountId = UUID.randomUUID();
        UUID parentProfileId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();

        ParentProfile parentProfile = new ParentProfile();
        parentProfile.setId(parentProfileId);

        ParentChildLink link = new ParentChildLink();
        link.setParentProfileId(parentProfileId);
        link.setStudentId(studentId);
        link.setStudentDisplayName("Be An");
        link.setStatus("VERIFIED");

        when(parentProfileRepository.findByAccount_Id(accountId)).thenReturn(Optional.of(parentProfile));
        when(parentChildLinkRepository.findByParentProfileIdAndStatus(parentProfileId, "VERIFIED"))
                .thenReturn(List.of(link));
        when(namedParameterJdbcTemplate.query(
                anyString(),
                any(MapSqlParameterSource.class),
                org.mockito.ArgumentMatchers.<RowMapper<ParentAssignedTourQueryService.AssignedTourFact>>any()))
                .thenReturn(List.of(new ParentAssignedTourQueryService.AssignedTourFact(
                        "Be An",
                        "Tour Da Lat",
                        "SCHEDULED",
                        LocalDate.of(2026, 8, 1),
                        UUID.randomUUID(),
                        "PUBLISHED"
                )));

        Optional<ParentAssignedTourQueryService.ParentAssignedTourSummary> summary = service.listForAccount(accountId);

        assertTrue(summary.isPresent());
        assertEquals(1, summary.get().linkedChildCount());
        assertEquals(1, summary.get().assignedTours().size());
        assertEquals("Tour Da Lat", summary.get().assignedTours().get(0).tourName());
    }
}
