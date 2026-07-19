package com.ventourkids.features.tracking.security;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.service.TrackingVisibilityService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TrackingSecurityTest {

    private final TrackingVisibilityService service = new TrackingVisibilityService();

    @Test
    void parentCannotViewVehicleLocationOutsideLinkedChildTourScope() {
        assertThatThrownBy(() -> service.assertParentVehicleScope(false))
                .isInstanceOfSatisfying(AppException.class, exception -> {
                    assertThat(exception.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(exception.getCode()).isEqualTo("TRK_LOCATION_SCOPE_DENIED");
                });
    }

    @Test
    void salesStaffCannotViewSelectedChildGps() {
        assertThatThrownBy(() -> service.assertSalesStaffCannotViewSelectedChildGps("SALES_STAFF"))
                .isInstanceOfSatisfying(AppException.class, exception -> {
                    assertThat(exception.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(exception.getCode()).isEqualTo("TRK_LOCATION_SCOPE_DENIED");
                });
    }

    @Test
    void rawTelemetryRequiresExplicitPermissionAndAuditReason() {
        assertThatThrownBy(() -> service.assertPreciseTelemetryAllowed(false, true))
                .isInstanceOfSatisfying(AppException.class, exception ->
                        assertThat(exception.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

        assertThatThrownBy(() -> service.assertPreciseTelemetryAllowed(true, false))
                .isInstanceOfSatisfying(AppException.class, exception ->
                        assertThat(exception.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void trackingScopeServiceDeniesUnauthorizedRolesAndMissingReasons() {
        com.ventourkids.features.tracking.repository.TrackerAssignmentRepository repository =
                org.mockito.Mockito.mock(com.ventourkids.features.tracking.repository.TrackerAssignmentRepository.class);
        com.ventourkids.features.tracking.repository.TrackingOperationAccessRepository accessRepository =
                org.mockito.Mockito.mock(com.ventourkids.features.tracking.repository.TrackingOperationAccessRepository.class);
        com.ventourkids.features.tracking.service.TrackingScopeService scopeService =
                new com.ventourkids.features.tracking.service.TrackingScopeService(repository, accessRepository);

        java.util.UUID operationPlanId = java.util.UUID.randomUUID();
        org.springframework.security.core.Authentication parent = com.ventourkids.features.tracking.testutil.TelemetryTestFactory.parentAuth(java.util.UUID.randomUUID());
        org.springframework.security.core.Authentication guide = com.ventourkids.features.tracking.testutil.TelemetryTestFactory.authWithRole("TOUR_GUIDE");
        org.mockito.Mockito.when(accessRepository.hasOperationAccess(
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.eq(operationPlanId)))
                .thenReturn(true);

        assertThat(scopeService.canViewOperationPlanLocations(parent, operationPlanId)).isTrue();
        assertThat(scopeService.canViewRawTelemetry(guide, null, true)).isFalse();
    }
}
