package com.ventourkids.management.operationplan.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link OperationPlanExecutionService} — mã TC: OPEXEC
 * (xem KTBMS-OPPLAN-TDD-002 §bổ sung 2026-08-01).
 */
class OperationPlanExecutionServiceTest {

    private JdbcTemplate jdbcTemplate;
    private OperationPlanExecutionService service;

    @BeforeEach
    void setUp() {
        jdbcTemplate = mock(JdbcTemplate.class);
        service = new OperationPlanExecutionService(jdbcTemplate, new ObjectMapper());
    }

    // ---------- scheduleWarning (static, pure) ----------

    private static final Instant START = Instant.parse("2026-08-01T08:00:00Z");
    private static final Instant END = Instant.parse("2026-08-01T10:00:00Z");

    @Test
        // OPEXEC-TC-001 — actual trước plannedStart → EARLY
    void scheduleWarningEarly() {
        assertEquals("EARLY",
                OperationPlanExecutionService.scheduleWarning(START, END, START.minus(5, ChronoUnit.MINUTES)));
    }

    @Test
        // OPEXEC-TC-002 — actual sau plannedEnd → LATE
    void scheduleWarningLate() {
        assertEquals("LATE",
                OperationPlanExecutionService.scheduleWarning(START, END, END.plus(5, ChronoUnit.MINUTES)));
    }

    @Test
        // OPEXEC-TC-003 — actual trong khoảng → null (on time)
    void scheduleWarningOnTime() {
        assertNull(OperationPlanExecutionService.scheduleWarning(START, END, START.plus(30, ChronoUnit.MINUTES)));
    }

    @Test
        // OPEXEC-TC-004 (biên) — actual == plannedStart / == plannedEnd → không cảnh báo
    void scheduleWarningBoundariesInclusive() {
        assertNull(OperationPlanExecutionService.scheduleWarning(START, END, START));
        assertNull(OperationPlanExecutionService.scheduleWarning(START, END, END));
    }

    @Test
        // OPEXEC-TC-004b — actual null → null
    void scheduleWarningNullActual() {
        assertNull(OperationPlanExecutionService.scheduleWarning(START, END, null));
    }

    // ---------- hasRuntimeSessions ----------

    @Test
        // OPEXEC-TC-007 — có session → true
    void hasRuntimeSessionsTrue() {
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), any(), any())).thenReturn(2L);
        assertTrue(service.hasRuntimeSessions(UUID.randomUUID()));
    }

    @Test
        // OPEXEC-TC-008 — không có session (0) → false
    void hasRuntimeSessionsFalseWhenZero() {
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), any(), any())).thenReturn(0L);
        assertFalse(service.hasRuntimeSessions(UUID.randomUUID()));
    }

    @Test
        // OPEXEC-TC-008b — query trả null → false (null-safe)
    void hasRuntimeSessionsFalseWhenNull() {
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), any(), any())).thenReturn(null);
        assertFalse(service.hasRuntimeSessions(UUID.randomUUID()));
    }

    // ---------- findIncompleteRequiredAttendanceItems ----------

    @Test
        // OPEXEC-TC-009 — còn item bắt buộc chưa xong → trả list id
    @SuppressWarnings("unchecked")
    void findIncompleteReturnsItems() {
        UUID id = UUID.randomUUID();
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), any())).thenReturn(List.of(id));
        List<UUID> result = service.findIncompleteRequiredAttendanceItems(UUID.randomUUID());
        assertEquals(List.of(id), result);
    }

    @Test
        // OPEXEC-TC-010 (biên) — đã xong hết → list rỗng (cho phép COMPLETE)
    @SuppressWarnings("unchecked")
    void findIncompleteReturnsEmpty() {
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), any())).thenReturn(List.of());
        assertTrue(service.findIncompleteRequiredAttendanceItems(UUID.randomUUID()).isEmpty());
    }

    // ---------- guideExecutionStatus scope branches (không cần DB) ----------

    @Test
        // OPEXEC-TC-011 — guide không có xe nào → NOT_STARTED
    void guideExecutionStatusNoVehicles() {
        assertEquals("NOT_STARTED",
                service.guideExecutionStatus("ATTENDANCE", UUID.randomUUID(), UUID.randomUUID(), List.of()));
    }

    @Test
        // OPEXEC-TC-011b — item gắn xe không thuộc guide → NOT_STARTED
    void guideExecutionStatusVehicleOutOfScope() {
        UUID itemVehicle = UUID.randomUUID();
        UUID myVehicle = UUID.randomUUID();
        assertEquals("NOT_STARTED",
                service.guideExecutionStatus("ATTENDANCE", UUID.randomUUID(), itemVehicle, List.of(myVehicle)));
    }
}
