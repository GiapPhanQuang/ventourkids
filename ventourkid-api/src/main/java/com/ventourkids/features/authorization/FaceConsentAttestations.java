package com.ventourkids.features.authorization;

import com.ventourkids.common.exception.AppException;
import org.springframework.http.HttpStatus;

import java.util.Map;

/** Parent attestations required when granting FACE_ATTENDANCE under Luật 91/2025/QH15. */
public final class FaceConsentAttestations {

    private FaceConsentAttestations() {
    }

    public static void requireWhenGrantingFace(
            boolean faceAuthorized,
            Boolean attestedLegalGuardian,
            Boolean attestedReadFaceNotice,
            Boolean attestedChildAssentIfAge7Plus) {
        if (!faceAuthorized) {
            return;
        }
        if (!Boolean.TRUE.equals(attestedLegalGuardian)
                || !Boolean.TRUE.equals(attestedReadFaceNotice)
                || !Boolean.TRUE.equals(attestedChildAssentIfAge7Plus)) {
            throw new AppException("CONSENT_FACE_ATTESTATION_REQUIRED",
                    "Parent must attest legal guardianship, having read the face notice, and child assent if aged 7 to under 16",
                    HttpStatus.BAD_REQUEST);
        }
    }

    public static void putProof(
            Map<String, Object> proof,
            boolean faceAuthorized,
            Boolean attestedLegalGuardian,
            Boolean attestedReadFaceNotice,
            Boolean attestedChildAssentIfAge7Plus) {
        if (!faceAuthorized) {
            return;
        }
        proof.put("attestedLegalGuardian", Boolean.TRUE.equals(attestedLegalGuardian));
        proof.put("attestedReadFaceNotice", Boolean.TRUE.equals(attestedReadFaceNotice));
        proof.put("attestedChildAssentIfAge7Plus", Boolean.TRUE.equals(attestedChildAssentIfAge7Plus));
        proof.put("faceNoticeLegalBasis", "91/2025/QH15");
        proof.put("faceNoticeDecree", "356/2025/NĐ-CP");
    }
}
