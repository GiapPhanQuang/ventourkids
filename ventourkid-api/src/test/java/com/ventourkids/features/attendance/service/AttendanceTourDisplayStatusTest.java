package com.ventourkids.features.attendance.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AttendanceTourDisplayStatusTest {

    @Test
    void prefersCompletedPlanOverBookingConfirmed() {
        assertThat(AttendanceSessionService.resolveDisplayTourStatus("CONFIRMED", "COMPLETED", null))
                .isEqualTo("COMPLETED");
    }

    @Test
    void prefersReadyToCompleteClosingWhilePlanInProgress() {
        assertThat(AttendanceSessionService.resolveDisplayTourStatus("ONGOING", "IN_PROGRESS", "READY_TO_COMPLETE"))
                .isEqualTo("READY_TO_COMPLETE");
    }

    @Test
    void prefersInProgressPlanOverBookingConfirmed() {
        assertThat(AttendanceSessionService.resolveDisplayTourStatus("CONFIRMED", "IN_PROGRESS", null))
                .isEqualTo("IN_PROGRESS");
    }

    @Test
    void fallsBackToBookingWhenPlanMissing() {
        assertThat(AttendanceSessionService.resolveDisplayTourStatus("CONFIRMED", null, null))
                .isEqualTo("CONFIRMED");
    }

    @Test
    void closingCompletedImpliesCompleted() {
        assertThat(AttendanceSessionService.resolveDisplayTourStatus("ONGOING", "IN_PROGRESS", "COMPLETED"))
                .isEqualTo("COMPLETED");
    }
}
