package com.ventourkids.features.parent.service;

import com.ventourkids.features.parent.entity.TripFieldGrant;
import com.ventourkids.features.parent.repository.TripFieldGrantRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Runtime checks for trip-scoped field capabilities (Track B grants).
 */
@Service
public class TripFieldGrantService {

    public static final String CAP_LIVESTREAM_VIEW = "LIVESTREAM_VIEW";
    public static final String CAP_LIVESTREAM_PUBLISH = "LIVESTREAM_PUBLISH";
    public static final String CAP_ATTENDANCE_OPERATE = "ATTENDANCE_OPERATE";
    public static final String CAP_MEDIA_UPLOAD = "MEDIA_UPLOAD";
    public static final String CAP_FACE_ENROLLMENT_CAPTURE = "FACE_ENROLLMENT_CAPTURE";

    private final TripFieldGrantRepository grantRepository;

    public TripFieldGrantService(TripFieldGrantRepository grantRepository) {
        this.grantRepository = grantRepository;
    }

    @Transactional(readOnly = true)
    public boolean hasActive(UUID accountId, UUID operationPlanId, String capability, UUID operationVehicleId) {
        if (accountId == null || operationPlanId == null || !StringUtils.hasText(capability)) {
            return false;
        }
        Instant now = Instant.now();
        List<TripFieldGrant> grants = grantRepository.findActiveByAccountAndPlan(accountId, operationPlanId);
        for (TripFieldGrant grant : grants) {
            if (grant.getExpiresAt() != null && !grant.getExpiresAt().isAfter(now)) {
                continue;
            }
            if (!capabilitiesContain(grant.getCapabilities(), capability)) {
                continue;
            }
            if (vehicleAllowed(grant, operationVehicleId)) {
                return true;
            }
        }
        return false;
    }

    @Transactional
    public int expireAllForPlan(UUID operationPlanId) {
        return grantRepository.expireAllForPlan(operationPlanId, Instant.now());
    }

    private static boolean capabilitiesContain(String capabilitiesJson, String capability) {
        if (!StringUtils.hasText(capabilitiesJson) || !StringUtils.hasText(capability)) {
            return false;
        }
        return capabilitiesJson.contains("\"" + capability + "\"")
                || capabilitiesJson.contains(capability);
    }

    private static boolean vehicleAllowed(TripFieldGrant grant, UUID operationVehicleId) {
        if (TripFieldGrant.SCOPE_ALL_PLAN.equals(grant.getVehicleScope())) {
            return true;
        }
        if (operationVehicleId == null) {
            // Caller did not specify a vehicle; ASSIGNED_VEHICLE grants still allow plan-level entry
            // points that later bind to the assigned vehicle.
            return grant.getOperationVehicleId() != null;
        }
        return operationVehicleId.equals(grant.getOperationVehicleId());
    }
}
