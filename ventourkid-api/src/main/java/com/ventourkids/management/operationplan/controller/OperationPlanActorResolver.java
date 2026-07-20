package com.ventourkids.management.operationplan.controller;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.repository.TourOperatorStaffProfileRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Mirrors {@code BookingActorResolver} for the Operation Plan bounded context. */
@Component
public class OperationPlanActorResolver {

    private final TourOperatorStaffProfileRepository tourOperatorStaffProfileRepository;

    public OperationPlanActorResolver(TourOperatorStaffProfileRepository tourOperatorStaffProfileRepository) {
        this.tourOperatorStaffProfileRepository = tourOperatorStaffProfileRepository;
    }

    public OperationPlanActor resolve(Authentication authentication) {
        UUID accountId = UUID.fromString(authentication.getName());
        Set<String> roles = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(authority -> authority.startsWith("ROLE_"))
                .map(authority -> authority.substring("ROLE_".length()))
                .collect(Collectors.toSet());

        UUID operatorProfileId = null;
        if (roles.contains("TOUR_OPERATOR_STAFF")) {
            operatorProfileId = tourOperatorStaffProfileRepository.findByAccount_Id(accountId)
                    .map(p -> p.getId())
                    .orElseThrow(() -> new AppException("OPPLAN_PROFILE_NOT_FOUND",
                            "Account " + accountId + " has role TOUR_OPERATOR_STAFF but no matching profile "
                                    + "record — role assignment and profile creation are out of sync.",
                            HttpStatus.CONFLICT));
        }
        return new OperationPlanActor(accountId, roles, operatorProfileId);
    }
}
