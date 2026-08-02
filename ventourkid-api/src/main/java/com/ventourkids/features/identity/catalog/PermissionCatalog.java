package com.ventourkids.features.identity.catalog;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * In-memory permission catalog (replaces {@code permissions} table).
 * Stable UUIDs derived from code keep admin API {@code permissionIds} compatible.
 */
public final class PermissionCatalog {
    private static final Map<String, Entry> BY_CODE = entries();
    private static final Map<UUID, Entry> BY_ID = indexById();

    private PermissionCatalog() {
    }

    public static List<Entry> all() {
        return List.copyOf(BY_CODE.values());
    }

    public static Optional<Entry> findById(UUID id) {
        return Optional.ofNullable(BY_ID.get(id));
    }

    public static Optional<Entry> findByCode(String code) {
        return Optional.ofNullable(BY_CODE.get(code));
    }

    public static UUID idForCode(String code) {
        return UUID.nameUUIDFromBytes(("ventourkids:permission:" + code).getBytes(StandardCharsets.UTF_8));
    }

    private static Map<UUID, Entry> indexById() {
        Map<UUID, Entry> map = new LinkedHashMap<>();
        BY_CODE.values().forEach(e -> map.put(e.id(), e));
        return Map.copyOf(map);
    }

    private static Map<String, Entry> entries() {
        Map<String, Entry> map = new LinkedHashMap<>();
        put(map, "PROFILE_READ", "Read own profile", "Read the authenticated account profile");
        put(map, "PROFILE_UPDATE", "Update own profile", "Update the authenticated account profile");
        put(map, "DATA_ANONYMIZATION_REQUEST", "Request anonymization", "Request account anonymization");
        put(map, "DATA_ANONYMIZATION_APPROVE", "Approve anonymization", "Approve account anonymization requests");
        put(map, "ACCOUNT_MANAGE", "Manage accounts", "Lock, unlock, and assign account roles");
        put(map, "DASHBOARD_ADMIN_VIEW", "View admin dashboard", "Access the administrator dashboard");
        put(map, "DASHBOARD_SCHOOL_VIEW", "View school dashboard", "Access the school dashboard");
        put(map, "DASHBOARD_STAFF_VIEW", "View staff dashboard", "Access the operational staff dashboard");
        put(map, "SCHOOL_MANAGE", "Manage schools", "Create and maintain school records");
        put(map, "USER_MANAGE", "Manage users", "View and maintain user accounts");
        put(map, "ROLE_MANAGE", "Manage roles", "Configure roles and permissions");
        put(map, "APPROVAL_VIEW", "View approvals", "Review administrative approval requests");
        put(map, "AUDIT_LOG_VIEW", "View audit logs", "Review security and administration audit logs");
        put(map, "TOUR_VIEW", "View tours", "View tour information");
        put(map, "TRACKING_VIEW", "View tracking", "View live tour tracking");
        put(map, "GPS_DEVICE_MANAGE", "Manage GPS devices", "Provision, rotate, and revoke GPS devices");
        put(map, "TRACKING_ASSIGN", "Assign GPS trackers", "Assign GPS devices to operation vehicles");
        put(map, "TRACKING_REPLACE", "Replace GPS trackers", "Replace a failed GPS device using a signed QR code");
        put(map, "TRACKING_ALERT_MANAGE", "Manage tracking alerts", "Acknowledge and resolve safety alerts");
        put(map, "TRACKING_POLICY_MANAGE", "Manage tracking policies", "Configure operation tracking thresholds");
        put(map, "TRACKING_INCIDENT_MANAGE", "Manage tracking incidents", "Create and review tracking incidents");
        put(map, "TRACKING_STAFF_MANAGE", "Manage tracking staff", "Assign operational staff to an operation plan");
        put(map, "TOUR_REQUEST_CREATE", "Create tour requests", "Create tour booking requests");
        put(map, "TOUR_REQUEST_VIEW", "View tour requests", "View and process tour requests");
        put(map, "TOUR_REQUEST_VIEW_OWN", "View own tour requests", "View own submitted tour requests");
        put(map, "TOUR_REQUEST_VIEW_ASSIGNED", "View assigned tour requests", "View assigned tour requests");
        put(map, "TOUR_REQUEST_REVIEW", "Review tour requests", "Review and approve tour requests");
        put(map, "BOOKING_VIEW", "View bookings", "View tour bookings");
        put(map, "BOOKING_MANAGE", "Manage bookings", "Manage tour bookings");
        put(map, "BOOKING_CONFIRM", "Confirm bookings", "Confirm tour bookings");
        put(map, "CONTRACT_VIEW", "View contracts", "View booking contracts");
        put(map, "CONTRACT_MANAGE", "Manage contracts", "Draft, edit, and submit booking contracts");
        put(map, "CONTRACT_APPROVE", "Approve contracts", "Approve or reject contracts pending review");
        put(map, "ROSTER_VIEW", "View rosters", "View tour participant rosters");
        put(map, "DOCUMENT_REVIEW", "Review documents", "Review tour documents and consent records");
        put(map, "TEACHER_VIEW", "View teachers", "View teacher records");
        put(map, "MESSAGE_VIEW", "View messages", "Access platform messaging");
        put(map, "LIVESTREAM_VIEW", "View livestream", "Watch live tour streams");
        put(map, "LIVESTREAM_MANAGE", "Manage livestream", "Start and stop live tour streams");
        put(map, "SESSION_MANAGE", "Manage sessions", "View and invalidate active sessions");
        put(map, "SYSTEM_POLICY_MANAGE", "Manage system policies", "Configure global system policies");
        put(map, "DATA_RETENTION_MANAGE", "Manage data retention", "Configure data retention policies");
        put(map, "TOURGUIDE_VIEW", "View tour guides", "View tour guide registries");
        put(map, "TOURGUIDE_MANAGE", "Manage tour guides", "Create and update tour guide registries");
        put(map, "TRANSPORT_PROVIDER_VIEW", "View transport providers", "View transport providers");
        put(map, "TRANSPORT_PROVIDER_MANAGE", "Manage transport providers", "Create and update transport providers");
        put(map, "VEHICLE_VIEW", "View vehicles", "View vehicles");
        put(map, "VEHICLE_MANAGE", "Manage vehicles", "Create and update vehicles");
        put(map, "TRACKER_VIEW", "View trackers", "View tracker registries");
        put(map, "TRACKER_MANAGE", "Manage trackers", "Create and update tracker registries");
        put(map, "OPERATIONPLAN_VIEW", "View operation plans", "View operation plans and checkpoints");
        put(map, "OPERATIONPLAN_MANAGE", "Manage operation plans", "Claim and update operation plans");
        put(map, "OPERATIONPLAN_APPROVE", "Approve operation plans", "Review and approve operation plans");
        put(map, "DESTINATION_VIEW", "View destinations", "View destination partner catalog");
        put(map, "DESTINATION_MANAGE", "Manage destinations", "Create and update destination partners");
        put(map, "ACTIVITY_VIEW", "View activities", "View activity catalog at destinations");
        put(map, "ACTIVITY_MANAGE", "Manage activities", "Create and update activity catalog entries");
        put(map, "TOURPACKAGE_VIEW", "View tour packages", "View tour package catalog");
        put(map, "TOURPACKAGE_MANAGE", "Manage tour packages", "Create and update tour packages");
        put(map, "MEDIA_UPLOAD", "Upload tour media", "Upload tour photos and videos for moderation");
        put(map, "MEDIA_VIEW", "View tour media", "View approved tour media timeline");
        put(map, "MEDIA_SEARCH_ALL_STUDENTS", "Search media of any student",
                "Filter tour media by any student on the roster; without it an account only sees its own child");
        put(map, "MEDIA_MANAGE", "Manage media storage", "Manage stored media objects");
        put(map, "MEDIA_MODERATE", "Moderate tour media", "Review, approve, or reject uploaded tour media");
        put(map, "FACE_ENROLLMENT_CAPTURE", "Capture face enrollment", "Register student face images for attendance");
        put(map, "ATTENDANCE_OPERATE", "Operate attendance", "Run face-assisted attendance sessions in the field");
        put(map, "INCIDENT_REPORT", "Report incidents", "Create incident reports and attach evidence from the field");
        put(map, "INCIDENT_VIEW", "View incidents", "View incident details and tour incident lists");
        put(map, "INCIDENT_VIEW_CHILD", "View child incidents", "View incident reports related to a linked child");
        put(map, "INCIDENT_MANAGE", "Manage incidents", "Acknowledge, escalate, and resolve incidents");
        put(map, "AI_CHATBOT_MANAGE", "Manage AI chatbot", "Configure AI chatbot knowledge and settings");
        put(map, "BLOG_MANAGE", "Manage blog posts", "Create, update, publish, and archive blog posts");
        return Map.copyOf(map);
    }

    private static void put(Map<String, Entry> map, String code, String name, String description) {
        map.put(code, new Entry(idForCode(code), code, name, description));
    }

    public record Entry(UUID id, String code, String name, String description) {
    }
}
