package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TrackingVisibilityServiceTest {
    private final TrackingVisibilityService service = new TrackingVisibilityService();

    @Test
    void deniesParentUnrelatedTourAndSalesStaffSelectedChildGps() {
        assertThatThrownBy(() -> service.assertParentVehicleScope(false))
                .isInstanceOf(AppException.class)
                .extracting("code")
                .isEqualTo("TRK_LOCATION_SCOPE_DENIED");

        assertThatThrownBy(() -> service.assertSalesStaffCannotViewSelectedChildGps("SALES_STAFF"))
                .isInstanceOf(AppException.class)
                .extracting("code")
                .isEqualTo("TRK_LOCATION_SCOPE_DENIED");
    }

    @Test
    void requiresAuditReasonForPreciseTelemetryAccess() {
        assertThatThrownBy(() -> service.assertPreciseTelemetryAllowed(true, false))
                .isInstanceOf(AppException.class)
                .extracting("code")
                .isEqualTo("TRK_AUDIT_REASON_REQUIRED");
    }
}
