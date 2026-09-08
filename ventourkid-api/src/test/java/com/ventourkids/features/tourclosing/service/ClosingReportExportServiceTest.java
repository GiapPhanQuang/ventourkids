package com.ventourkids.features.tourclosing.service;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ClosingReportExportServiceTest {

    private final ClosingReportExportService service = new ClosingReportExportService();

    @Test
    void renderHtml_usesVehicleLabelAndVietnameseIncidentEnums() {
        String html = service.renderHtml(Map.of(
                "generatedAt", "2026-08-30T03:28:00Z",
                "tour", Map.of(
                        "schoolName", "Truong A",
                        "tourPackageName", "Tour demo",
                        "plannedDate", "2026-08-30",
                        "studentCount", 39,
                        "operationPlanId", "plan-1",
                        "actualHeadcounts", List.of(Map.of(
                                "operationVehicleId", "6609a0dc-cebc-4685-adc4-b561b3c8f3ab",
                                "vehicleLabel", "Xe 1 · 51A-12345",
                                "studentCount", 39,
                                "teacherCount", 1,
                                "parentCount", 2,
                                "totalCount", 42))),
                "checkpoints", List.of(),
                "handover", Map.of("ok", true, "confirmedCount", 1, "vehicleCount", 1),
                "finalAttendance", Map.of("ok", true, "present", 39, "expected", 39),
                "incidents", Map.of("ok", true, "openCount", 0),
                "incidentsDetail", List.of(Map.of(
                        "title", "Có học sinh bị ngã",
                        "type", "INJURY",
                        "severity", "CRITICAL",
                        "status", "CLOSED",
                        "locationText", "Sân trường",
                        "description", "Học sinh bị ngã khi tham quan.",
                        "affectedStudentNames", List.of("Nguyễn Văn A"),
                        "affectedStudentsLabel", "Nguyễn Văn A",
                        "occurredAt", "2026-08-30T03:28:00Z"))));

        assertThat(html)
                .contains("Xe 1 · 51A-12345")
                .doesNotContain("6609a0dc-cebc-4685-adc4-b561b3c8f3ab")
                .contains("Chấn thương")
                .contains("Khẩn cấp")
                .contains("Đã đóng")
                .contains("Nguyễn Văn A")
                .contains("Sân trường")
                .contains("Học sinh bị ngã khi tham quan.")
                .doesNotContain(">INJURY<")
                .doesNotContain(">CRITICAL<")
                .doesNotContain(">CLOSED<");
    }
}
