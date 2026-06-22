package com.ventourkids.features.identity.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.identity.dto.AccountResponse;
import com.ventourkids.features.identity.dto.ProfileUpdateRequest;
import com.ventourkids.features.identity.service.ProfileService;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/me/profile")
public class ProfileController {
    private final ProfileService profileService;

    public ProfileController(ProfileService profileService) {
        this.profileService = profileService;
    }

    @GetMapping
    public ApiResponse<AccountResponse> getOwnProfile(Authentication authentication) {
        return ApiResponse.success("Profile loaded successfully", profileService.getOwnProfile(accountId(authentication)));
    }

    @PatchMapping
    public ApiResponse<AccountResponse> updateOwnProfile(
            Authentication authentication,
            @Valid @RequestBody ProfileUpdateRequest request
    ) {
        return ApiResponse.success("Profile updated successfully", profileService.updateOwnProfile(accountId(authentication), request));
    }

    private UUID accountId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }
}
