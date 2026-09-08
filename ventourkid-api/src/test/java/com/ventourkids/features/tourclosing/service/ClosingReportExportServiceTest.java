package com.ventourkids.features.tourclosing.service;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ClosingReportExportServiceTest {

    private final ClosingReportExportService service = new ClosingReportExportService();

    @Test
    void renderHtml_usesVehicleLabelAndVietnameseIncidentEnums() {
        Map<String, Object> incident = new java.util.LinkedHashMap<>();
        incident.put("title", "Có học sinh bị ngã");
        incident.put("type", "INJURY");
        incident.put("severity", "CRITICAL");
        incident.put("status", "CLOSED");
        incident.put("locationText", "Sân trường");
        incident.put("description", "Học sinh bị ngã khi tham quan.");
        incident.put("affectedStudentNames", List.of("Nguyễn Văn A"));
        incident.put("affectedStudentsLabel", "Nguyễn Văn A");
        incident.put("occurredAt", "2026-08-30T03:28:00Z");
        incident.put("reporterName", "Võ Hướng Dẫn");
        incident.put("reporterRole", "TOUR_GUIDE");
        incident.put("acknowledgedAt", "2026-08-30T03:40:00Z");
        incident.put("acknowledgedByName", "Nguyễn Manager");
        incident.put("resolvedAt", "2026-08-30T04:10:00Z");
        incident.put("resolvedByName", "Nguyễn Manager");
        incident.put("resolutionNote", "Đã sơ cứu và theo dõi ổn định.");
        incident.put("evidenceCount", 1);
        incident.put("evidencesSummary", List.of(Map.of(
                "caption", "Ảnh vết thương",
                "contentType", "PHOTO")));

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
                "incidentsDetail", List.of(incident)));

        assertThat(html)
                .contains("Xe 1 · 51A-12345")
                .doesNotContain("6609a0dc-cebc-4685-adc4-b561b3c8f3ab")
                .contains("Chấn thương")
                .contains("Khẩn cấp")
                .contains("Đã đóng")
                .contains("Nguyễn Văn A")
                .contains("Sân trường")
                .contains("Học sinh bị ngã khi tham quan.")
                .contains("Tổng 1 · Đã đóng/giải quyết 1 · Còn mở 0 · Cao/Khẩn cấp 1")
                .contains("Võ Hướng Dẫn")
                .contains("HDV")
                .contains("Timeline xử lý")
                .contains("Đã sơ cứu và theo dõi ổn định.")
                .contains("Ảnh vết thương")
                .doesNotContain(">INJURY<")
                .doesNotContain(">CRITICAL<")
                .doesNotContain(">CLOSED<");
    }

    @Test
    void renderHtml_handlesLegacyIncidentSnapshotWithoutNewFields() {
        String html = service.renderHtml(Map.of(
                "tour", Map.of("schoolName", "Truong B"),
                "checkpoints", List.of(),
                "handover", Map.of(),
                "finalAttendance", Map.of(),
                "incidents", Map.of("ok", true, "openCount", 0),
                "incidentsDetail", List.of(Map.of(
                        "title", "Sự cố cũ",
                        "type", "DELAY",
                        "severity", "LOW",
                        "status", "OPEN",
                        "description", "Xe đến muộn"))));

        assertThat(html)
                .contains("Tổng 1 · Đã đóng/giải quyết 0 · Còn mở 1 · Cao/Khẩn cấp 0")
                .contains("Sự cố cũ")
                .contains("Trễ lịch trình")
                .contains("Không có")
                .doesNotContain("Ghi chú xử lý");
    }
}
