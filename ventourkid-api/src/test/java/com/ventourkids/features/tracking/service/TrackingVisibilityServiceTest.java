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

    @Test
    void trkP2Dto001TourManagerSeesDeviceIdAndRawMetadata() {
        com.ventourkids.features.tracking.entity.TelemetryEvent event = com.ventourkids.features.tracking.testutil.TelemetryTestFactory.telemetry(
                java.util.UUID.randomUUID(), new java.math.BigDecimal("21.0"), new java.math.BigDecimal("105.8"), java.time.Instant.now());
        com.ventourkids.features.tracking.dto.TrackerLocationDto dto = service.sanitize(event, "TOUR_MANAGER", false);
        org.assertj.core.api.Assertions.assertThat(dto.deviceId()).isNotNull();
        org.assertj.core.api.Assertions.assertThat(dto.rawDeviceMetadataVisible()).isTrue();
    }

    @Test
    void trkP2Dto002ParentVehicleLocationHasNullDeviceIdAndNoRawMetadata() {
        com.ventourkids.features.tracking.entity.TelemetryEvent event = com.ventourkids.features.tracking.testutil.TelemetryTestFactory.telemetry(
                java.util.UUID.randomUUID(), new java.math.BigDecimal("21.0"), new java.math.BigDecimal("105.8"), java.time.Instant.now());
        com.ventourkids.features.tracking.dto.TrackerLocationDto dto = service.sanitize(event, "PARENT", false);
        org.assertj.core.api.Assertions.assertThat(dto.deviceId()).isNull();
        org.assertj.core.api.Assertions.assertThat(dto.rawDeviceMetadataVisible()).isFalse();
    }
}
