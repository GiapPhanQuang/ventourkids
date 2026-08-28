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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ParentNotificationRecipientResolverTest {

    private static final UUID PLAN_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID STUDENT_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID PARENT_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");

    @Mock
    private JdbcTemplate jdbcTemplate;

    @InjectMocks
    private ParentNotificationRecipientResolver resolver;

    @Test
    void findParentAccountIdsForRosterStudents_scopesToThoseRosterRows() {
        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        when(jdbcTemplate.query(sqlCaptor.capture(), any(RowMapper.class), any(), any(), any()))
                .thenReturn(List.of(PARENT_ID));

        assertThat(resolver.findParentAccountIdsForRosterStudents(PLAN_ID, List.of(STUDENT_ID)))
                .containsExactly(PARENT_ID);

        String sql = sqlCaptor.getValue();
        assertThat(sql).contains("FROM booking_roster_students brs");
        assertThat(sql).contains("brs.id IN (?)");
        assertThat(sql).doesNotContain("WHERE pl.operation_plan_id = ?");
        verify(jdbcTemplate).query(anyString(), any(RowMapper.class), eq(STUDENT_ID), eq(PLAN_ID), eq(PLAN_ID));
    }

    @Test
    void findParentAccountIdsForRosterStudents_emptyWhenNoStudents() {
        assertThat(resolver.findParentAccountIdsForRosterStudents(PLAN_ID, List.of())).isEmpty();
        verify(jdbcTemplate, never()).query(anyString(), any(RowMapper.class), any(), any(), any());
    }
}
