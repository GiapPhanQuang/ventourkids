package com.ventourkids.features.notification.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationRecipientResolverTeacherSchoolTest {

    private static final UUID PLAN_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID BOOKING_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID ACCOUNT_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");

    @Mock
    private JdbcTemplate jdbcTemplate;

    @InjectMocks
    private NotificationRecipientResolver resolver;

    @Test
    void findAccompanyingTeacherAccountIds_doesNotRequireVehicle() {
        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        when(jdbcTemplate.query(sqlCaptor.capture(), any(RowMapper.class), eq(PLAN_ID), eq(PLAN_ID)))
                .thenReturn(List.of(ACCOUNT_ID));

        assertThat(resolver.findAccompanyingTeacherAccountIds(PLAN_ID)).containsExactly(ACCOUNT_ID);
        assertThat(sqlCaptor.getValue()).contains("TEACHER", "HOMEROOM_TEACHER");
        assertThat(sqlCaptor.getValue()).doesNotContain("operation_vehicle_id IS NOT NULL");
    }

    @Test
    void findSchoolRepresentativeAccountIds_queriesSchoolRepsOfOwningSchool() {
        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        when(jdbcTemplate.query(sqlCaptor.capture(), any(RowMapper.class), eq(PLAN_ID), eq(BOOKING_ID)))
                .thenReturn(List.of(ACCOUNT_ID));

        assertThat(resolver.findSchoolRepresentativeAccountIds(PLAN_ID, BOOKING_ID)).containsExactly(ACCOUNT_ID);
        assertThat(sqlCaptor.getValue()).contains("role_type = 'SCHOOL_REP'");
        assertThat(sqlCaptor.getValue()).contains("b.school_id");
    }
}
