package com.ventourkids.features.parent.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.entity.School;
import com.ventourkids.features.identity.entity.SchoolRepresentativeProfile;
import com.ventourkids.features.identity.repository.SchoolRepresentativeProfileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link InvitationAuthorizationService} — mã TC: IAUTHZ (xem KTBMS-PARENT-TDD-001 §3.6).
 */
class InvitationAuthorizationServiceTest {

    private static final UUID ACTOR = UUID.randomUUID();
    private static final UUID PLAN = UUID.randomUUID();
    private static final UUID SCHOOL = UUID.randomUUID();

    private SchoolRepresentativeProfileRepository profileRepository;
    private JdbcTemplate jdbcTemplate;
    private InvitationAuthorizationService service;

    @BeforeEach
    void setUp() {
        profileRepository = mock(SchoolRepresentativeProfileRepository.class);
        jdbcTemplate = mock(JdbcTemplate.class);
        service = new InvitationAuthorizationService(profileRepository, jdbcTemplate);
    }

    @Test
        // IAUTHZ-TC-003 — thiếu ROSTER_VIEW → PAR_INVITE_FORBIDDEN
    void assertCanInviteThrowsWithoutRosterView() {
        AppException ex = assertThrows(AppException.class,
                () -> service.assertCanInvite(ACTOR, Set.of("SOMETHING_ELSE"), PLAN));
        assertEquals("PAR_INVITE_FORBIDDEN", ex.getCode());
    }

    @Test
        // IAUTHZ-TC-004 — có ROSTER_VIEW + quyền cross-school → cho phép (không cần check trường)
    void assertCanInviteAllowsCrossSchoolPermission() {
        service.assertCanInvite(ACTOR, Set.of("ROSTER_VIEW", "BOOKING_MANAGE"), PLAN);
    }

    @Test
        // IAUTHZ-TC-001 — ROSTER_VIEW-only, plan thuộc trường của actor → cho phép
    @SuppressWarnings("unchecked")
    void assertCanInviteAllowsWhenPlanBelongsToActorSchool() {
        School school = mock(School.class);
        when(school.getId()).thenReturn(SCHOOL);
        SchoolRepresentativeProfile profile = mock(SchoolRepresentativeProfile.class);
        when(profile.getSchool()).thenReturn(school);
        when(profileRepository.findByAccountId(ACTOR)).thenReturn(Optional.of(profile));
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), any())).thenReturn(List.of(SCHOOL));

        service.assertCanInvite(ACTOR, Set.of("ROSTER_VIEW"), PLAN);
    }

    @Test
        // IAUTHZ-TC-002 — ROSTER_VIEW-only, plan KHÔNG thuộc trường actor → forbidden; canInvite=false
    @SuppressWarnings("unchecked")
    void canInviteFalseWhenPlanNotOwned() {
        School school = mock(School.class);
        when(school.getId()).thenReturn(SCHOOL);
        SchoolRepresentativeProfile profile = mock(SchoolRepresentativeProfile.class);
        when(profile.getSchool()).thenReturn(school);
        when(profileRepository.findByAccountId(ACTOR)).thenReturn(Optional.of(profile));
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), any()))
                .thenReturn(List.of(UUID.randomUUID())); // trường khác

        assertFalse(service.canInvite(ACTOR, Set.of("ROSTER_VIEW"), PLAN));
    }

    @Test
        // IAUTHZ-TC-001b — canInvite true khi cross-school
    void canInviteTrueForCrossSchool() {
        assertTrue(service.canInvite(ACTOR, Set.of("ROSTER_VIEW", "OPERATIONPLAN_MANAGE"), PLAN));
    }
}
