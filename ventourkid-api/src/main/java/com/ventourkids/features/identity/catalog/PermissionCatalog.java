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
        put(map, "TOUR_REQUEST_CREATE", "Create tour requests", "Create tour booking requests");
        put(map, "TOUR_REQUEST_VIEW", "View tour requests", "View and process tour requests");
        put(map, "TOUR_REQUEST_VIEW_OWN", "View own tour requests", "View own submitted tour requests");
        put(map, "TOUR_REQUEST_VIEW_ASSIGNED", "View assigned tour requests", "View assigned tour requests");
        put(map, "TOUR_REQUEST_REVIEW", "Review tour requests", "Review and approve tour requests");
        put(map, "BOOKING_VIEW", "View bookings", "View tour bookings");
        put(map, "BOOKING_MANAGE", "Manage bookings", "Manage tour bookings");
        put(map, "BOOKING_CONFIRM", "Confirm bookings", "Confirm tour bookings");
        put(map, "CONTRACT_VIEW", "View contracts", "View booking contracts");
        put(map, "CONTRACT_MANAGE", "Manage contracts", "Manage booking contracts");
        put(map, "ROSTER_VIEW", "View rosters", "View tour participant rosters");
        put(map, "DOCUMENT_REVIEW", "Review documents", "Review tour documents and consent records");
        put(map, "TEACHER_VIEW", "View teachers", "View teacher records");
        put(map, "MESSAGE_VIEW", "View messages", "Access platform messaging");
        put(map, "LIVESTREAM_VIEW", "View livestream", "Watch live tour streams");
        put(map, "LIVESTREAM_MANAGE", "Manage livestream", "Start and stop live tour streams");
        put(map, "SESSION_MANAGE", "Manage sessions", "View and invalidate active sessions");
        put(map, "SYSTEM_POLICY_MANAGE", "Manage system policies", "Configure global system policies");
        put(map, "DATA_RETENTION_MANAGE", "Manage data retention", "Configure data retention policies");
        put(map, "MEDIA_UPLOAD", "Upload tour media", "Upload tour photos and videos for moderation");
        put(map, "MEDIA_VIEW", "View tour media", "View approved tour media timeline");
        put(map, "MEDIA_MANAGE", "Manage media storage", "Manage stored media objects");
        put(map, "MEDIA_MODERATE", "Moderate tour media", "Review, approve, or reject uploaded tour media");
        put(map, "BLOG_MANAGE", "Manage blog posts", "Create, update, publish, and archive blog posts");
        return Map.copyOf(map);
    }

    private static void put(Map<String, Entry> map, String code, String name, String description) {
        map.put(code, new Entry(idForCode(code), code, name, description));
    }

    public record Entry(UUID id, String code, String name, String description) {
    }
}
