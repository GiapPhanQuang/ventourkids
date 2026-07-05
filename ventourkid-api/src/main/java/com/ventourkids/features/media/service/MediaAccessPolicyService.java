package com.ventourkids.features.media.service;

import com.ventourkids.common.exception.AppException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class MediaAccessPolicyService {
    public void assertCanUploadAsAccompanyingParent(UUID actorId, UUID tourId) {
        requireContext(actorId, tourId);
    }

    public void assertCanViewTourMedia(UUID actorId, UUID tourId) {
        requireContext(actorId, tourId);
    }

    public void assertCanViewChildMedia(UUID actorId, UUID tourId, UUID studentId) {
        requireContext(actorId, tourId);
        if (studentId == null) {
            throw new AppException("MED-006", "studentId is required for My Child media filter", HttpStatus.BAD_REQUEST);
        }
    }

    public void assertCanModerate(UUID actorId) {
        if (actorId == null) {
            throw new AppException("MED-001", "Authenticated actor is required", HttpStatus.UNAUTHORIZED);
        }
    }

    private void requireContext(UUID actorId, UUID tourId) {
        if (actorId == null) {
            throw new AppException("MED-001", "Authenticated actor is required", HttpStatus.UNAUTHORIZED);
        }
        if (tourId == null) {
            throw new AppException("MED-002", "tourId is required", HttpStatus.BAD_REQUEST);
        }
    }
}
