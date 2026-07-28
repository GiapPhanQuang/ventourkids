package com.ventourkids.features.attendance.controller;

import com.ventourkids.features.facevector.controller.FaceVectorController;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class AttendanceAuthorizationAnnotationTest {

    @Test
    void attendanceSessionControllerRequiresTourGuideRole() {
        PreAuthorize annotation = AttendanceSessionController.class.getAnnotation(PreAuthorize.class);

        assertThat(annotation).isNotNull();
        assertThat(annotation.value()).isEqualTo("hasRole('TOUR_GUIDE')");
    }

    @Test
    void faceAttendanceCaptureEndpointsRequireTourGuideRole() throws NoSuchMethodException {
        assertThat(FaceVectorController.class
                .getMethod("captureAttendance",
                        com.ventourkids.features.facevector.dto.FaceAttendanceCaptureRequest.class,
                        org.springframework.security.core.Authentication.class)
                .getAnnotation(PreAuthorize.class)
                .value())
                .isEqualTo("hasRole('TOUR_GUIDE')");

        assertThat(FaceVectorController.class
                .getMethod("captureAttendanceImage",
                        UUID.class,
                        UUID.class,
                        UUID.class,
                        UUID.class,
                        UUID.class,
                        java.math.BigDecimal.class,
                        Integer.class,
                        org.springframework.web.multipart.MultipartFile.class,
                        org.springframework.security.core.Authentication.class)
                .getAnnotation(PreAuthorize.class)
                .value())
                .isEqualTo("hasRole('TOUR_GUIDE')");
    }
}
