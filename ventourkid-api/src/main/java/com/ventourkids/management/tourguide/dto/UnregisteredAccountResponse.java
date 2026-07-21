package com.ventourkids.management.tourguide.dto;

import java.util.UUID;

public record UnregisteredAccountResponse(UUID accountId, String fullName, String email, String phoneNumber) {
}
