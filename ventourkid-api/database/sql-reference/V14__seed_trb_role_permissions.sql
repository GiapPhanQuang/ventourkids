-- Tour Request & Booking workflow permissions (KTBMS-TRB-IMP-001 §14).
-- The JWT/session permission list is resolved from these tables
-- (account_roles -> role_permissions -> permissions), NOT from the
-- com.ventourkids.security.permission.AccountPermission Java enum, which is
-- only used as a type-safe string constant inside SecurityConfig and is not
-- itself a source of truth.

INSERT INTO permissions (id, code, name, description, created_at, updated_at)
VALUES
    ('10000000-0000-4000-8000-000000000021', 'TOUR_REQUEST_CREATE', 'Create tour requests', 'Submit a new tour request (school) or draft (sales)', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000022', 'TOUR_REQUEST_VIEW_OWN', 'View own tour requests', 'View tour requests submitted by the actor''s own school', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000023', 'TOUR_REQUEST_VIEW_ASSIGNED', 'View assigned tour requests', 'View tour requests pending sales review', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000024', 'TOUR_REQUEST_REVIEW', 'Accept or reject tour requests', 'Accept/reject a pending tour request', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000025', 'BOOKING_VIEW', 'View bookings', 'View booking draft/proposal/confirmation status', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000026', 'BOOKING_MANAGE', 'Manage bookings', 'Update booking proposal terms or cancel a booking', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000027', 'BOOKING_CONFIRM', 'Confirm bookings', 'Confirm a booking proposal or request changes', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000028', 'CONTRACT_VIEW', 'View contracts', 'View contract tracking status', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000029', 'CONTRACT_MANAGE', 'Manage contracts', 'Create/review/send/upload-signed/cancel a contract', NOW(), NOW())
ON CONFLICT (code) DO NOTHING;

WITH grants(role_code, permission_code) AS (
    VALUES
        ('SCHOOL_REPRESENTATIVE', 'TOUR_REQUEST_CREATE'),
        ('SCHOOL_REPRESENTATIVE', 'TOUR_REQUEST_VIEW_OWN'),
        ('SCHOOL_REPRESENTATIVE', 'BOOKING_VIEW'),
        ('SCHOOL_REPRESENTATIVE', 'BOOKING_CONFIRM'),
        ('SCHOOL_REPRESENTATIVE', 'CONTRACT_VIEW'),

        ('SALES_STAFF', 'TOUR_REQUEST_CREATE'),
        ('SALES_STAFF', 'TOUR_REQUEST_VIEW_ASSIGNED'),
        ('SALES_STAFF', 'TOUR_REQUEST_REVIEW'),
        ('SALES_STAFF', 'BOOKING_VIEW'),
        ('SALES_STAFF', 'BOOKING_MANAGE'),
        ('SALES_STAFF', 'CONTRACT_VIEW'),
        ('SALES_STAFF', 'CONTRACT_MANAGE'),

        ('TOUR_MANAGER', 'BOOKING_VIEW'),
        ('TOUR_MANAGER', 'CONTRACT_VIEW'),

        ('ADMIN', 'TOUR_REQUEST_CREATE'),
        ('ADMIN', 'TOUR_REQUEST_VIEW_OWN'),
        ('ADMIN', 'TOUR_REQUEST_VIEW_ASSIGNED'),
        ('ADMIN', 'TOUR_REQUEST_REVIEW'),
        ('ADMIN', 'BOOKING_VIEW'),
        ('ADMIN', 'BOOKING_MANAGE'),
        ('ADMIN', 'BOOKING_CONFIRM'),
        ('ADMIN', 'CONTRACT_VIEW'),
        ('ADMIN', 'CONTRACT_MANAGE')
)
INSERT INTO role_permissions (role_id, permission_id, granted_at)
SELECT r.id, p.id, NOW()
FROM grants g
JOIN roles r ON r.code = g.role_code
JOIN permissions p ON p.code = g.permission_code
ON CONFLICT (role_id, permission_id) DO NOTHING;
