package com.ventourkids.features.booking.controller;

import java.util.Set;
import java.util.UUID;

/**
 * Resolved identity context for the current request — accountId (JWT subject),
 * role names (without the Spring "ROLE_" prefix), and the profile id matching
 * whichever booking-relevant role the account has (null for ADMIN, which has
 * no domain profile and is granted full visibility by BookingService/ContractService).
 */
public record BookingActor(UUID accountId, Set<String> roles, UUID profileId) {

    public String primaryBookingRole() {
        if (roles.contains("SCHOOL_REPRESENTATIVE")) {
            return "SCHOOL_REPRESENTATIVE";
        }
        if (roles.contains("SALES_STAFF")) {
            return "SALES_STAFF";
        }
        if (roles.contains("TOUR_MANAGER")) {
            return "TOUR_MANAGER";
        }
        return roles.stream().findFirst().orElse(null);
    }
}
