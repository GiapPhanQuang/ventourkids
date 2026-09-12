package com.ventourkids.features.tourclosing.service;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * Render post-tour operation report as Word-compatible {@code .doc} (HTML-in-.doc, same approach as contracts).
 */
@Service
public class ClosingReportExportService {

    public byte[] renderDoc(Map<String, Object> snapshot) {
        String html = renderHtml(snapshot != null ? snapshot : Map.of());
        byte[] body = html.getBytes(StandardCharsets.UTF_8);
        byte[] bom = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
        byte[] out = new byte[bom.length + body.length];
        System.arraycopy(bom, 0, out, 0, bom.length);
        System.arraycopy(body, 0, out, bom.length, body.length);
        return out;
    }

    @SuppressWarnings("unchecked")
    String renderHtml(Map<String, Object> snapshot) {
        Map<String, Object> tour = asMap(snapshot.get("tour"));
        List<Map<String, Object>> checkpoints = asMapList(snapshot.get("checkpoints"));
        List<Map<String, Object>> incidents = asMapList(snapshot.get("incidentsDetail"));
        Map<String, Object> handover = asMap(snapshot.get("handover"));
        Map<String, Object> finalAttendance = asMap(snapshot.get("finalAttendance"));

        StringBuilder sb = new StringBuilder();
        sb.append("<html xmlns:o=\"urn:schemas-microsoft-com:office:office\" ")
                .append("xmlns:w=\"urn:schemas-microsoft-com:office:word\" xmlns=\"http://www.w3.org/TR/REC-html40\">")
                .append("<head><meta charset=\"utf-8\"><title>Báo cáo sau tour</title><style>")
                .append("@page{size:21cm 29.7cm;margin:2cm;} ")
                .append("body{font-family:'Times New Roman',serif;font-size:12pt;line-height:1.4;} ")
                .append("h1{font-size:16pt;text-align:center;} h2{font-size:13pt;margin-top:14pt;} ")
                .append("table{width:100%;border-collapse:collapse;margin:8pt 0;} ")
                .append("th,td{border:1px solid #333;padding:4pt 6pt;vertical-align:top;text-align:left;} ")
                .append("th{background:#f0f0f0;} </style></head><body>");

        sb.append("<h1>BÁO CÁO VẬN HÀNH SAU TOUR</h1>");
        sb.append("<p style=\"text-align:center\"><i>VentourKids</i></p>");

        sb.append("<h2>1. Thông tin tour</h2><table>");
        row(sb, "Trường", str(tour.get("schoolName")));
        row(sb, "Người đại diện trường", formatSchoolRep(tour));
        row(sb, "Gói tour", str(tour.get("tourPackageName")));
        row(sb, "Ngày kế hoạch", formatDate(tour.get("plannedDate")));
        row(sb, "Tổng số học sinh", str(tour.get("studentCount")));
        Object amount = tour.get("totalAmount");
        if (amount == null) {
            amount = tour.get("totalAmountDisplay");
        }
        row(sb, "Tổng tiền tour", formatMoney(amount));
        row(sb, "Mã operation plan", str(tour.get("operationPlanId")));
        row(sb, "Thời điểm sinh báo cáo", formatDateTime(snapshot.get("generatedAt")));
        sb.append("</table>");

        List<Map<String, Object>> headcounts = asMapList(tour.get("actualHeadcounts"));
        if (!headcounts.isEmpty()) {
            sb.append("<h2>Sĩ số thực tế theo xe</h2>");
            sb.append("<table><tr><th>Xe</th><th>HS</th><th>GV</th><th>PH</th><th>Tổng</th></tr>");
            for (Map<String, Object> hc : headcounts) {
                sb.append("<tr><td>").append(esc(vehicleLabel(hc))).append("</td>")
                        .append("<td>").append(esc(str(hc.get("studentCount")))).append("</td>")
                        .append("<td>").append(esc(str(hc.get("teacherCount")))).append("</td>")
                        .append("<td>").append(esc(str(hc.get("parentCount")))).append("</td>")
                        .append("<td>").append(esc(str(hc.get("totalCount")))).append("</td></tr>");
            }
            sb.append("</table>");
        }

        sb.append("<h2>2. Checkpoint & thời gian xác nhận</h2>");
        sb.append("<table><tr><th>#</th><th>Tên mốc</th><th>Loại</th><th>Giờ kế hoạch</th>")
                .append("<th>Xác nhận</th><th>Số xe đã xác nhận</th></tr>");
        int i = 1;
        for (Map<String, Object> cp : checkpoints) {
            sb.append("<tr><td>").append(i++).append("</td><td>").append(esc(str(cp.get("name")))).append("</td>")
                    .append("<td>").append(esc(checkpointKindLabel(str(cp.get("kind"))))).append("</td>")
                    .append("<td>").append(esc(formatDateTime(cp.get("plannedStart")))).append("</td>")
                    .append("<td>").append(esc(formatDateTime(cp.get("confirmedAt")))).append("</td>")
                    .append("<td>").append(esc(str(cp.get("vehiclesConfirmed")))).append("</td></tr>");
        }
        if (checkpoints.isEmpty()) {
            sb.append("<tr><td colspan=\"6\">Chưa có dữ liệu checkpoint.</td></tr>");
        }
        sb.append("</table>");

        sb.append("<h2>3. Checklist đóng tour</h2><table>");
        row(sb, "Điểm danh cuối (toàn tour)",
                gateOk(finalAttendance)
                        + " · " + str(finalAttendance.get("present")) + "/"
                        + str(finalAttendance.get("expected")) + " học sinh có mặt");
        row(sb, "Bàn giao học sinh",
                gateOk(handover) + " · " + str(handover.get("confirmedCount")) + "/"
                        + str(handover.get("vehicleCount")) + " xe");
        Map<String, Object> incidentsGate = asMap(snapshot.get("incidents"));
        row(sb, "Sự cố đã chốt", gateOk(incidentsGate)
                + " · mở: " + str(incidentsGate.get("openCount")));
        sb.append("</table>");

        sb.append("<h2>4. Sự cố</h2>");
        if (incidents.isEmpty()) {
            sb.append("<p>Không có sự cố ghi nhận trên tour này.</p>");
        } else {
            sb.append("<p><b>").append(esc(incidentSummaryLine(incidents))).append("</b></p>");
            int n = 1;
            for (Map<String, Object> inc : incidents) {
                sb.append("<h3 style=\"font-size:12pt;margin:12pt 0 4pt\">")
                        .append(n++).append(". ").append(esc(str(inc.get("title")))).append("</h3>");
                sb.append("<table>");
                row(sb, "Loại", incidentTypeLabel(str(inc.get("type"))));
                row(sb, "Mức độ", incidentSeverityLabel(str(inc.get("severity"))));
                row(sb, "Trạng thái", incidentStatusLabel(str(inc.get("status"))));
                row(sb, "Thời điểm xảy ra", formatDateTime(inc.get("occurredAt")));
                row(sb, "HS liên quan", affectedStudentsLabel(inc));
                row(sb, "Vị trí", str(firstNonBlank(inc.get("locationText"), inc.get("location"))));
                row(sb, "Chi tiết", str(inc.get("description")));
                row(sb, "Người báo cáo", formatReporter(inc));
                row(sb, "Timeline xử lý", formatIncidentTimeline(inc));
                if (hasText(inc.get("resolutionNote"))) {
                    row(sb, "Ghi chú xử lý", str(inc.get("resolutionNote")));
                }
                row(sb, "Bằng chứng", formatEvidenceSummary(inc));
                if (inc.get("latitude") != null && inc.get("longitude") != null) {
                    row(sb, "GPS", str(inc.get("latitude")) + ", " + str(inc.get("longitude")));
                }
                if (Boolean.TRUE.equals(inc.get("offlineCreated"))
                        || "true".equalsIgnoreCase(String.valueOf(inc.get("offlineCreated")))) {
                    row(sb, "Nguồn", "Báo cáo offline (đã đồng bộ)");
                }
                sb.append("</table>");
            }
        }

        List<Map<String, Object>> vehicleInspections = asMapList(snapshot.get("vehicleInspections"));
        sb.append("<h2>5. Kiểm tra xe / Đổi xe</h2>");
        if (vehicleInspections.isEmpty()) {
            sb.append("<p>Không có xe bị ký không đạt trên tour này.</p>");
        } else {
            sb.append("<table><tr><th>Xe không đạt</th><th>Lý do</th><th>Thời điểm fail</th>")
                    .append("<th>Xe thay thế</th><th>Thời điểm đổi</th></tr>");
            for (Map<String, Object> row : vehicleInspections) {
                String failed = firstNonBlank(
                        row.get("failedPlate"),
                        row.get("failedDriverName"),
                        "—");
                String replaced = firstNonBlank(
                        row.get("replacementPlate"),
                        row.get("replacementDriverName"),
                        Boolean.TRUE.equals(row.get("awaitingReplacement")) ? "Chờ đổi xe" : "—");
                sb.append("<tr><td>").append(esc(failed));
                if (hasText(row.get("failedDriverName"))
                        && !String.valueOf(row.get("failedDriverName")).equals(failed)) {
                    sb.append(" · ").append(esc(str(row.get("failedDriverName"))));
                }
                sb.append("</td><td>").append(esc(str(row.get("reason")))).append("</td>")
                        .append("<td>").append(esc(formatDateTime(row.get("failedAt")))).append("</td>")
                        .append("<td>").append(esc(replaced));
                if (hasText(row.get("replacementDriverName"))
                        && hasText(row.get("replacementPlate"))) {
                    sb.append(" · ").append(esc(str(row.get("replacementDriverName"))));
                }
                sb.append("</td><td>")
                        .append(esc(formatDateTime(row.get("replacedAt")))).append("</td></tr>");
            }
            sb.append("</table>");
        }

        sb.append("<p style=\"margin-top:24pt\"><i>Báo cáo được sinh tự động sau khi checklist đóng tour đạt đủ điều kiện.</i></p>");
        sb.append("</body></html>");
        return sb.toString();
    }

    private static void row(StringBuilder sb, String label, String value) {
        sb.append("<tr><th style=\"width:35%\">").append(esc(label)).append("</th><td>")
                .append(esc(value)).append("</td></tr>");
    }

    private static String formatSchoolRep(Map<String, Object> tour) {
        String name = str(tour.get("schoolRepName"));
        String title = str(tour.get("schoolRepTitle"));
        String phone = str(tour.get("schoolRepPhone"));
        StringBuilder s = new StringBuilder(name);
        if (StringUtils.hasText(title) && !"—".equals(title)) {
            s.append(" (").append(title).append(")");
        }
        if (StringUtils.hasText(phone) && !"—".equals(phone)) {
            s.append(" · ").append(phone);
        }
        return s.toString();
    }

    private static String gateOk(Map<String, Object> gate) {
        Object ok = gate.get("ok");
        return Boolean.TRUE.equals(ok) || "true".equalsIgnoreCase(String.valueOf(ok)) ? "OK" : "Chưa đạt";
    }

    private static String checkpointKindLabel(String kind) {
        if (kind == null || kind.isBlank() || "—".equals(kind)) {
            return "—";
        }
        return switch (kind.trim().toUpperCase()) {
            case "PICKUP" -> "Đón học sinh";
            case "DROPOFF" -> "Trả học sinh";
            case "NORMAL" -> "Điểm dừng";
            case "MEAL" -> "Ăn uống";
            default -> kind;
        };
    }

    private static String incidentTypeLabel(String type) {
        if (type == null || type.isBlank() || "—".equals(type)) {
            return "—";
        }
        return switch (type.trim().toUpperCase()) {
            case "MEDICAL" -> "Y tế";
            case "BEHAVIORAL" -> "Hành vi";
            case "INJURY" -> "Chấn thương";
            case "LOST_STUDENT" -> "Mất học sinh";
            case "DELAY" -> "Trễ lịch trình";
            case "PROPERTY_DAMAGE" -> "Hư hỏng tài sản";
            case "OTHER" -> "Khác";
            default -> type;
        };
    }

    private static String incidentSeverityLabel(String severity) {
        if (severity == null || severity.isBlank() || "—".equals(severity)) {
            return "—";
        }
        return switch (severity.trim().toUpperCase()) {
            case "LOW" -> "Thấp";
            case "MEDIUM" -> "Trung bình";
            case "HIGH" -> "Cao";
            case "CRITICAL" -> "Khẩn cấp";
            default -> severity;
        };
    }

    private static String incidentStatusLabel(String status) {
        if (status == null || status.isBlank() || "—".equals(status)) {
            return "—";
        }
        return switch (status.trim().toUpperCase()) {
            case "OPEN" -> "Mới";
            case "ACKNOWLEDGED" -> "Đã tiếp nhận";
            case "ESCALATED" -> "Đã leo thang";
            case "RESOLVED" -> "Đã giải quyết";
            case "CLOSED" -> "Đã đóng";
            default -> status;
        };
    }

    private static String incidentSummaryLine(List<Map<String, Object>> incidents) {
        int total = incidents.size();
        int closed = 0;
        int open = 0;
        int high = 0;
        for (Map<String, Object> inc : incidents) {
            String status = String.valueOf(inc.get("status") == null ? "" : inc.get("status")).trim().toUpperCase();
            if ("CLOSED".equals(status) || "RESOLVED".equals(status)) {
                closed++;
            } else if ("OPEN".equals(status) || "ACKNOWLEDGED".equals(status) || "ESCALATED".equals(status)) {
                open++;
            }
            String severity = String.valueOf(inc.get("severity") == null ? "" : inc.get("severity")).trim().toUpperCase();
            if ("HIGH".equals(severity) || "CRITICAL".equals(severity)) {
                high++;
            }
        }
        return "Tổng " + total + " · Đã đóng/giải quyết " + closed
                + " · Còn mở " + open + " · Cao/Khẩn cấp " + high;
    }

    private static String formatReporter(Map<String, Object> inc) {
        String name = firstNonBlank(inc.get("reporterName"));
        String role = firstNonBlank(inc.get("reporterRole"));
        if (name == null && role == null) {
            return "—";
        }
        if (name != null && role != null) {
            return name + " (" + reporterRoleLabel(role) + ")";
        }
        return name != null ? name : reporterRoleLabel(role);
    }

    private static String reporterRoleLabel(String role) {
        if (role == null || role.isBlank()) {
            return "—";
        }
        return switch (role.trim().toUpperCase()) {
            case "TOUR_GUIDE" -> "HDV";
            case "TEACHER" -> "Giáo viên";
            case "TOUR_MANAGER" -> "Tour Manager";
            case "TOUR_OPERATOR_STAFF" -> "Operator";
            case "SCHOOL_REPRESENTATIVE" -> "Đại diện trường";
            default -> role;
        };
    }

    private static String formatIncidentTimeline(Map<String, Object> inc) {
        StringBuilder sb = new StringBuilder();
        sb.append("Báo cáo: ").append(formatDateTime(inc.get("occurredAt")));
        if (hasText(inc.get("acknowledgedAt"))) {
            sb.append(" → Tiếp nhận: ").append(formatDateTime(inc.get("acknowledgedAt")));
            String by = firstNonBlank(inc.get("acknowledgedByName"));
            if (by != null) {
                sb.append(" (").append(by).append(")");
            }
        }
        if (hasText(inc.get("resolvedAt"))) {
            sb.append(" → Giải quyết: ").append(formatDateTime(inc.get("resolvedAt")));
            String by = firstNonBlank(inc.get("resolvedByName"));
            if (by != null) {
                sb.append(" (").append(by).append(")");
            }
        }
        return sb.toString();
    }

    private static String formatEvidenceSummary(Map<String, Object> inc) {
        Object countObj = inc.get("evidenceCount");
        int count = 0;
        if (countObj instanceof Number number) {
            count = number.intValue();
        } else if (countObj != null) {
            try {
                count = Integer.parseInt(String.valueOf(countObj));
            } catch (NumberFormatException ignored) {
                count = 0;
            }
        }
        List<Map<String, Object>> summaries = asMapList(inc.get("evidencesSummary"));
        if (count <= 0 && summaries.isEmpty()) {
            return "Không có";
        }
        StringBuilder sb = new StringBuilder(String.valueOf(Math.max(count, summaries.size()))).append(" mục");
        List<String> captions = summaries.stream()
                .map(item -> firstNonBlank(item.get("caption"), item.get("fileName"), item.get("contentType")))
                .filter(StringUtils::hasText)
                .limit(5)
                .toList();
        if (!captions.isEmpty()) {
            sb.append(": ").append(String.join("; ", captions));
        }
        return sb.toString();
    }

    private static boolean hasText(Object value) {
        return value != null && StringUtils.hasText(String.valueOf(value))
                && !"null".equalsIgnoreCase(String.valueOf(value).trim())
                && !"—".equals(String.valueOf(value).trim());
    }

    private static String vehicleLabel(Map<String, Object> row) {
        String label = firstNonBlank(
                row.get("vehicleLabel"),
                row.get("externalLabel"),
                row.get("plateNumber"),
                row.get("vehicleType"),
                row.get("operationVehicleId"));
        return str(label);
    }

    private static String affectedStudentsLabel(Map<String, Object> incident) {
        Object label = incident.get("affectedStudentsLabel");
        if (label != null && StringUtils.hasText(String.valueOf(label))) {
            return str(label);
        }
        Object names = incident.get("affectedStudentNames");
        if (names instanceof List<?> list && !list.isEmpty()) {
            String joined = list.stream()
                    .filter(item -> item != null && StringUtils.hasText(String.valueOf(item)))
                    .map(item -> String.valueOf(item).trim())
                    .collect(java.util.stream.Collectors.joining(", "));
            if (StringUtils.hasText(joined)) {
                return joined;
            }
        }
        return "—";
    }

    private static String firstNonBlank(Object... values) {
        if (values == null) {
            return null;
        }
        for (Object value : values) {
            if (value == null) {
                continue;
            }
            String s = String.valueOf(value).trim();
            if (!s.isEmpty() && !"null".equalsIgnoreCase(s)) {
                return s;
            }
        }
        return null;
    }

    private static String formatMoney(Object value) {
        if (value == null) {
            return "—";
        }
        try {
            java.math.BigDecimal amount = value instanceof java.math.BigDecimal bd
                    ? bd
                    : new java.math.BigDecimal(String.valueOf(value));
            java.text.NumberFormat nf = java.text.NumberFormat.getInstance(java.util.Locale.forLanguageTag("vi-VN"));
            nf.setMaximumFractionDigits(0);
            return nf.format(amount) + " đ";
        } catch (RuntimeException ex) {
            return str(value);
        }
    }

    private static String formatDate(Object value) {
        if (value == null) {
            return "—";
        }
        String raw = String.valueOf(value).trim();
        if (raw.matches("\\d{4}-\\d{2}-\\d{2}")) {
            String[] p = raw.split("-");
            return p[2] + "/" + p[1] + "/" + p[0];
        }
        return formatDateTime(value);
    }

    private static String formatDateTime(Object value) {
        if (value == null) {
            return "—";
        }
        String raw = String.valueOf(value).trim();
        if (raw.isEmpty()) {
            return "—";
        }
        try {
            java.time.Instant instant;
            if (raw.matches("\\d+(\\.\\d+)?")) {
                double epoch = Double.parseDouble(raw);
                long seconds = (long) epoch;
                instant = java.time.Instant.ofEpochSecond(seconds, (long) ((epoch - seconds) * 1_000_000_000L));
            } else {
                instant = java.time.Instant.parse(raw);
            }
            return java.time.format.DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy")
                    .withZone(java.time.ZoneId.of("Asia/Ho_Chi_Minh"))
                    .format(instant);
        } catch (RuntimeException ex) {
            return raw;
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object value) {
        if (value instanceof Map<?, ?> map) {
            return (Map<String, Object>) map;
        }
        return Map.of();
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> asMapList(Object value) {
        if (value instanceof List<?> list) {
            return list.stream()
                    .filter(Map.class::isInstance)
                    .map(item -> (Map<String, Object>) item)
                    .toList();
        }
        return List.of();
    }

    private static String str(Object value) {
        if (value == null) {
            return "—";
        }
        String s = String.valueOf(value).trim();
        return s.isEmpty() ? "—" : s;
    }

    private static String esc(String value) {
        return value
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
}
