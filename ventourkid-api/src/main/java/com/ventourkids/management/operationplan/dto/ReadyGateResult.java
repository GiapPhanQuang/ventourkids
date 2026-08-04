package com.ventourkids.management.operationplan.dto;

/**
 * One READY hard-gate outcome (EDS-002 §6), enriched for Progress Hub deep-links.
 * {@code code} matches gate ids (e.g. G11-roster).
 */
public record ReadyGateResult(
        String code,
        boolean passed,
        String message,
        String stage,
        String fixTab,
        int priority,
        boolean blocking) {

    /** Build a hard gate with catalogued stage / fixTab / priority. */
    public static ReadyGateResult of(String code, boolean passed, String message) {
        Meta meta = Meta.forCode(code);
        return new ReadyGateResult(
                code, passed, message, meta.stage(), meta.fixTab(), meta.priority(), true);
    }

    private record Meta(String stage, String fixTab, int priority) {
        static Meta forCode(String code) {
            return switch (code == null ? "" : code) {
                case "G11-roster" -> new Meta("ROSTER", "Danh sách", 10);
                case "G11-group" -> new Meta("SEATING", "Phân xe", 20);
                case "G11-vehicle" -> new Meta("SEATING", "Phân xe", 25);
                case "G11-guide" -> new Meta("RESOURCES", "Tài nguyên", 30);
                case "G11-tracker" -> new Meta("RESOURCES", "Tài nguyên", 35);
                case "G-COORD" -> new Meta("ITINERARY", "Lịch trình", 40);
                case "G17-meal" -> new Meta("ITINERARY", "Lịch trình", 45);
                case "G-EXECUTION-ITEMS" -> new Meta("ITINERARY", "Lịch trình", 50);
                case "G-PREP" -> new Meta("PREP", "Chuẩn bị", 60);
                case "G16-insurance" -> new Meta("PREP", "Bảo hiểm", 65);
                case "G-CONSENT" -> new Meta("CONSENT", "Đồng thuận", 55);
                default -> new Meta("LAUNCH", "Sẵn sàng", 100);
            };
        }
    }
}
