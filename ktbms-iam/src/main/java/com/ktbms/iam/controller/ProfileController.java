package com.ktbms.iam.controller;

import com.ktbms.iam.domain.entity.User;
import com.ktbms.iam.dto.request.UpdateProfileRequest;
import com.ktbms.iam.dto.response.ProfileResponse;
import com.ktbms.iam.service.ProfileService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Profile endpoints for authenticated users.
 * UC-AUTH-05: GET  /api/v1/me/profile
 * UC-AUTH-06: PATCH /api/v1/me/profile
 */
@RestController
@RequestMapping("/api/v1/me")
@RequiredArgsConstructor
public class ProfileController {

    private final ProfileService profileService;

    /**
     * UC-AUTH-05: View own profile.
     * Returns masked PII fields (BR-65).
     */
    @GetMapping("/profile")
    public ResponseEntity<ProfileResponse> getProfile(
        @RequestAttribute("_iam_user") User currentUser
    ) {
        return ResponseEntity.ok(profileService.getOwnProfile(currentUser.getId()));
    }

    /**
     * UC-AUTH-06: Update allowed profile fields.
     * Role, status, auth_provider are not editable here.
     */
    @PatchMapping("/profile")
    public ResponseEntity<ProfileResponse> updateProfile(
        @RequestAttribute("_iam_user") User currentUser,
        @RequestBody UpdateProfileRequest req
    ) {
        return ResponseEntity.ok(profileService.updateOwnProfile(currentUser.getId(), req));
    }
}
