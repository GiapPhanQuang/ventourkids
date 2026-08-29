package com.ventourkids.features.tracking.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GuideLocationSnapshotServiceTest {

    @Test
    void treatsCompletedAndCancelledPlansAsTrackingEnded() {
        assertTrue(GuideLocationSnapshotService.isTrackingEnded("COMPLETED"));
        assertTrue(GuideLocationSnapshotService.isTrackingEnded("cancelled"));
        assertFalse(GuideLocationSnapshotService.isTrackingEnded("IN_PROGRESS"));
        assertFalse(GuideLocationSnapshotService.isTrackingEnded(null));
        assertFalse(GuideLocationSnapshotService.isTrackingEnded(""));
    }
}
