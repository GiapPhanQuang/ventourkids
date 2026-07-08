-- ============================================================
-- TRACKING TEST SEED DATA
-- Run directly on Supabase/PostgreSQL after restoring supabase_backup.sql.
--
-- Main operation_plan_id:
--   aaaaaaaa-0000-4000-8000-000000000001
--
-- What this seed covers:
--   - 1 school representative account/profile
--   - 1 school, 1 student selected for tracking
--   - 1 booking + booking version + approved operation plan
--   - 3 vehicle trackers + 1 selected-student tracker
--   - telemetry history for last-known, trail, raw telemetry, and incident trace tests
--   - sample ingestion logs and audit rows
--
-- Safe to re-run. It uses fixed UUIDs and ON CONFLICT upserts.
-- ============================================================

-- Clears a failed transaction if this script is re-run in the same SQL editor tab
-- after an earlier seed error. PostgreSQL only emits a warning if no transaction exists.
ROLLBACK;

BEGIN;

-- ------------------------------------------------------------
-- 1. Minimal booking context required by operation_plans FK chain
-- ------------------------------------------------------------
INSERT INTO accounts (
  id, phone_number, password_hash, full_name, status,
  created_at, updated_at, username, email, terms_accepted_at,
  terms_version, auth_provider
)
VALUES (
  '11111111-2000-4000-8000-000000000001',
  '+84900000001',
  NULL,
  'Tracking Test School Representative',
  'ACTIVE',
  NOW(),
  NOW(),
  'tracking_school_rep',
  'tracking.school.rep@example.test',
  NOW(),
  'v1',
  'LOCAL'
)
ON CONFLICT (id) DO UPDATE
SET phone_number = EXCLUDED.phone_number,
    full_name = EXCLUDED.full_name,
    status = EXCLUDED.status,
    updated_at = NOW(),
    username = EXCLUDED.username,
    email = EXCLUDED.email,
    terms_accepted_at = EXCLUDED.terms_accepted_at,
    terms_version = EXCLUDED.terms_version,
    auth_provider = EXCLUDED.auth_provider;

INSERT INTO schools (
  id, address_line, created_at, email, name, phone, status, updated_at, website_url
)
VALUES (
  '11111111-1000-4000-8000-000000000001',
  '1 Trang Tien, Hoan Kiem, Ha Noi',
  NOW(),
  'tracking.school@example.test',
  'Tracking Test Primary School',
  '+842400000001',
  'ACTIVE',
  NOW(),
  'https://tracking-school.example.test'
)
ON CONFLICT (id) DO UPDATE
SET address_line = EXCLUDED.address_line,
    email = EXCLUDED.email,
    name = EXCLUDED.name,
    phone = EXCLUDED.phone,
    status = EXCLUDED.status,
    updated_at = NOW(),
    website_url = EXCLUDED.website_url;

INSERT INTO school_representative_profiles (
  id, contact_email, contact_phone, created_at, department, full_name,
  position_title, updated_at, account_id, school_id, participation_reason
)
VALUES (
  '11111111-3000-4000-8000-000000000001',
  'tracking.school.rep@example.test',
  '+84900000001',
  NOW(),
  'Student Affairs',
  'Tracking Test School Representative',
  'Teacher',
  NOW(),
  '11111111-2000-4000-8000-000000000001',
  '11111111-1000-4000-8000-000000000001',
  'Tracking flow test data'
)
ON CONFLICT (id) DO UPDATE
SET contact_email = EXCLUDED.contact_email,
    contact_phone = EXCLUDED.contact_phone,
    department = EXCLUDED.department,
    full_name = EXCLUDED.full_name,
    position_title = EXCLUDED.position_title,
    updated_at = NOW(),
    account_id = EXCLUDED.account_id,
    school_id = EXCLUDED.school_id,
    participation_reason = EXCLUDED.participation_reason;

INSERT INTO students (
  id, school_id, student_code, full_name, date_of_birth, gender,
  parent_name, parent_phone_encrypted, parent_phone_masked, identity_hash,
  created_at, updated_at
)
VALUES (
  '22222222-0000-4000-8000-000000000001',
  '11111111-1000-4000-8000-000000000001',
  'TRACK-STUDENT-001',
  'Tracking Selected Student',
  DATE '2016-05-20',
  'FEMALE',
  'Tracking Test Parent',
  'mock-encrypted-phone',
  '******0001',
  'tracking-selected-student-001',
  NOW(),
  NOW()
)
ON CONFLICT (id) DO UPDATE
SET school_id = EXCLUDED.school_id,
    student_code = EXCLUDED.student_code,
    full_name = EXCLUDED.full_name,
    date_of_birth = EXCLUDED.date_of_birth,
    gender = EXCLUDED.gender,
    parent_name = EXCLUDED.parent_name,
    parent_phone_encrypted = EXCLUDED.parent_phone_encrypted,
    parent_phone_masked = EXCLUDED.parent_phone_masked,
    identity_hash = EXCLUDED.identity_hash,
    updated_at = NOW();

INSERT INTO bookings (
  id, confirmed_by_profile_id, status, confirmed_at, created_at, updated_at,
  desired_tour_date, expected_student_count, sales_staff_profile_id,
  school_representative_profile_id, special_requirements, target_grade,
  tour_package_id, version
)
VALUES (
  'aaaaaaaa-0000-4000-8000-000000000101',
  NULL,
  'DRAFT',
  NULL,
  NOW(),
  NOW(),
  CURRENT_DATE + 7,
  90,
  NULL,
  '11111111-3000-4000-8000-000000000001',
  'Tracking test booking',
  'GRADE_4',
  NULL,
  1
)
ON CONFLICT (id) DO UPDATE
SET status = EXCLUDED.status,
    updated_at = NOW(),
    desired_tour_date = EXCLUDED.desired_tour_date,
    expected_student_count = EXCLUDED.expected_student_count,
    school_representative_profile_id = EXCLUDED.school_representative_profile_id,
    special_requirements = EXCLUDED.special_requirements,
    target_grade = EXCLUDED.target_grade,
    version = EXCLUDED.version;

INSERT INTO booking_versions (
  id, created_at, deposit_amount, number_of_students, number_of_tour_guides,
  number_of_trackers, position_title, price_per_student, representative_full_name,
  representative_gender, status, updated_at, version_no, booking_id,
  deposit_percent, number_of_vehicles, other_info, vehicle_type
)
VALUES (
  'aaaaaaaa-0000-4000-8000-000000000102',
  NOW(),
  1000000.00,
  90,
  3,
  4,
  'Teacher',
  350000.00,
  'Tracking Test School Representative',
  'FEMALE',
  'ACCEPTED',
  NOW(),
  1,
  'aaaaaaaa-0000-4000-8000-000000000101',
  10.00,
  3,
  'Tracking mock booking version',
  '45-seat coach'
)
ON CONFLICT (id) DO UPDATE
SET deposit_amount = EXCLUDED.deposit_amount,
    number_of_students = EXCLUDED.number_of_students,
    number_of_tour_guides = EXCLUDED.number_of_tour_guides,
    number_of_trackers = EXCLUDED.number_of_trackers,
    price_per_student = EXCLUDED.price_per_student,
    representative_full_name = EXCLUDED.representative_full_name,
    representative_gender = EXCLUDED.representative_gender,
    status = EXCLUDED.status,
    updated_at = NOW(),
    booking_id = EXCLUDED.booking_id,
    deposit_percent = EXCLUDED.deposit_percent,
    number_of_vehicles = EXCLUDED.number_of_vehicles,
    other_info = EXCLUDED.other_info,
    vehicle_type = EXCLUDED.vehicle_type;

INSERT INTO operation_plans (
  id, booking_id, booking_version_id, created_at, status, updated_at
)
VALUES (
  'aaaaaaaa-0000-4000-8000-000000000001',
  'aaaaaaaa-0000-4000-8000-000000000101',
  'aaaaaaaa-0000-4000-8000-000000000102',
  NOW(),
  'APPROVED',
  NOW()
)
ON CONFLICT (id) DO UPDATE
SET booking_id = EXCLUDED.booking_id,
    booking_version_id = EXCLUDED.booking_version_id,
    status = EXCLUDED.status,
    updated_at = NOW();

-- ------------------------------------------------------------
-- 2. GPS devices
-- ------------------------------------------------------------
INSERT INTO gps_devices (
  id, created_at, credential_ref, credential_status, device_code,
  last_authenticated_at, last_seen_at, tracker_state, updated_at
)
VALUES
  ('bbbbbbbb-0000-4000-8000-000000000001', NOW(), 'cred-ref-vehicle-001', 'ACTIVE', 'GPS-TEST-001', NOW() - INTERVAL '1 minute',  NOW() - INTERVAL '1 minute',  'ACTIVE',       NOW()),
  ('bbbbbbbb-0000-4000-8000-000000000002', NOW(), 'cred-ref-vehicle-002', 'ACTIVE', 'GPS-TEST-002', NOW() - INTERVAL '16 minutes', NOW() - INTERVAL '16 minutes', 'STALE',        NOW()),
  ('bbbbbbbb-0000-4000-8000-000000000003', NOW(), 'cred-ref-vehicle-003', 'ACTIVE', 'GPS-TEST-003', NOW() - INTERVAL '4 minutes',  NOW() - INTERVAL '4 minutes',  'LOW_BATTERY',  NOW()),
  ('bbbbbbbb-0000-4000-8000-000000000004', NOW(), 'cred-ref-student-001', 'ACTIVE', 'GPS-TEST-STUDENT-001', NOW() - INTERVAL '5 minutes', NOW() - INTERVAL '5 minutes', 'LAST_KNOWN', NOW())
ON CONFLICT (device_code) DO UPDATE
SET credential_ref = EXCLUDED.credential_ref,
    credential_status = EXCLUDED.credential_status,
    last_authenticated_at = EXCLUDED.last_authenticated_at,
    last_seen_at = EXCLUDED.last_seen_at,
    tracker_state = EXCLUDED.tracker_state,
    updated_at = NOW();

-- If an older seed already created active assignments for these device codes,
-- deactivate them so the active-device unique index does not block this seed.
UPDATE tracker_assignments ta
SET active = false,
    updated_at = NOW()
WHERE ta.device_id IN (
  SELECT gd.id
  FROM gps_devices gd
  WHERE gd.device_code IN (
    'GPS-TEST-001',
    'GPS-TEST-002',
    'GPS-TEST-003',
    'GPS-TEST-STUDENT-001'
  )
)
AND ta.id NOT IN (
  'cccccccc-0000-4000-8000-000000000001',
  'cccccccc-0000-4000-8000-000000000002',
  'cccccccc-0000-4000-8000-000000000003',
  'cccccccc-0000-4000-8000-000000000004'
);

-- ------------------------------------------------------------
-- 3. Tracker assignments
-- ------------------------------------------------------------
INSERT INTO tracker_assignments (
  id, active, assigned_at, created_at, operation_plan_id, replaced, replaced_at,
  school_confirmed_authorization, selected_tracker_reason, target_id,
  target_type, updated_at, device_id
)
VALUES
  ('cccccccc-0000-4000-8000-000000000001', true, NOW() - INTERVAL '2 hours', NOW(), 'aaaaaaaa-0000-4000-8000-000000000001', false, NULL, true, NULL, 'dddddddd-0000-4000-8000-000000000001', 'VEHICLE', NOW(), (SELECT id FROM gps_devices WHERE device_code = 'GPS-TEST-001')),
  ('cccccccc-0000-4000-8000-000000000002', true, NOW() - INTERVAL '2 hours', NOW(), 'aaaaaaaa-0000-4000-8000-000000000001', false, NULL, true, NULL, 'dddddddd-0000-4000-8000-000000000002', 'VEHICLE', NOW(), (SELECT id FROM gps_devices WHERE device_code = 'GPS-TEST-002')),
  ('cccccccc-0000-4000-8000-000000000003', true, NOW() - INTERVAL '2 hours', NOW(), 'aaaaaaaa-0000-4000-8000-000000000001', false, NULL, true, NULL, 'dddddddd-0000-4000-8000-000000000003', 'VEHICLE', NOW(), (SELECT id FROM gps_devices WHERE device_code = 'GPS-TEST-003')),
  ('cccccccc-0000-4000-8000-000000000004', true, NOW() - INTERVAL '2 hours', NOW(), 'aaaaaaaa-0000-4000-8000-000000000001', false, NULL, true, 'Student requires individual tracker for pickup/dropoff verification', '22222222-0000-4000-8000-000000000001', 'SELECTED_STUDENT', NOW(), (SELECT id FROM gps_devices WHERE device_code = 'GPS-TEST-STUDENT-001'))
ON CONFLICT (id) DO UPDATE
SET active = EXCLUDED.active,
    assigned_at = EXCLUDED.assigned_at,
    operation_plan_id = EXCLUDED.operation_plan_id,
    replaced = EXCLUDED.replaced,
    replaced_at = EXCLUDED.replaced_at,
    school_confirmed_authorization = EXCLUDED.school_confirmed_authorization,
    selected_tracker_reason = EXCLUDED.selected_tracker_reason,
    target_id = EXCLUDED.target_id,
    target_type = EXCLUDED.target_type,
    updated_at = NOW(),
    device_id = EXCLUDED.device_id;

-- ------------------------------------------------------------
-- 4. Telemetry events
-- ------------------------------------------------------------
INSERT INTO telemetry_events (
  id, accuracy_meters, assignment_id, battery_level, event_id,
  ingestion_source, latitude, longitude, nonce_hash, received_at,
  recorded_at, sequence_no, signal_quality, signature_hash, source_type, device_id
)
VALUES
  -- Vehicle 1: active route near Hoan Kiem
  ('eeeeeeee-0000-4000-8000-000000000001', 6.00, 'cccccccc-0000-4000-8000-000000000001', 86, 'eeeeeeee-1000-4000-8000-000000000001', 'REST', 21.028511, 105.852598, 'mock-nonce-v1-001', NOW() - INTERVAL '28 minutes', NOW() - INTERVAL '28 minutes', 1, 91, 'mock-signature-v1-001', 'GPS', (SELECT id FROM gps_devices WHERE device_code = 'GPS-TEST-001')),
  ('eeeeeeee-0000-4000-8000-000000000002', 5.00, 'cccccccc-0000-4000-8000-000000000001', 84, 'eeeeeeee-1000-4000-8000-000000000002', 'REST', 21.030120, 105.850900, 'mock-nonce-v1-002', NOW() - INTERVAL '1 minute',  NOW() - INTERVAL '1 minute',  2, 93, 'mock-signature-v1-002', 'GPS', (SELECT id FROM gps_devices WHERE device_code = 'GPS-TEST-001')),

  -- Vehicle 2: stale near Van Mieu
  ('eeeeeeee-0000-4000-8000-000000000003', 8.00, 'cccccccc-0000-4000-8000-000000000002', 62, 'eeeeeeee-1000-4000-8000-000000000003', 'REST', 21.027763, 105.835730, 'mock-nonce-v2-001', NOW() - INTERVAL '16 minutes', NOW() - INTERVAL '16 minutes', 1, 76, 'mock-signature-v2-001', 'GPS', (SELECT id FROM gps_devices WHERE device_code = 'GPS-TEST-002')),

  -- Vehicle 3: low battery near Ho Chi Minh Mausoleum
  ('eeeeeeee-0000-4000-8000-000000000004', 10.00, 'cccccccc-0000-4000-8000-000000000003', 12, 'eeeeeeee-1000-4000-8000-000000000004', 'MQTT', 21.037074, 105.833819, 'mock-nonce-v3-001', NOW() - INTERVAL '4 minutes', NOW() - INTERVAL '4 minutes', 1, 80, 'mock-signature-v3-001', 'GPS', (SELECT id FROM gps_devices WHERE device_code = 'GPS-TEST-003')),

  -- Selected student: enough points for last-known, trail, and incident trace
  ('eeeeeeee-0000-4000-8000-000000000005', 7.00, 'cccccccc-0000-4000-8000-000000000004', 78, 'eeeeeeee-1000-4000-8000-000000000005', 'REST', 21.033800, 105.850100, 'mock-nonce-s1-001', NOW() - INTERVAL '50 minutes', NOW() - INTERVAL '50 minutes', 1, 88, 'mock-signature-s1-001', 'GPS', (SELECT id FROM gps_devices WHERE device_code = 'GPS-TEST-STUDENT-001')),
  ('eeeeeeee-0000-4000-8000-000000000006', 7.00, 'cccccccc-0000-4000-8000-000000000004', 77, 'eeeeeeee-1000-4000-8000-000000000006', 'REST', 21.034600, 105.848800, 'mock-nonce-s1-002', NOW() - INTERVAL '35 minutes', NOW() - INTERVAL '35 minutes', 2, 87, 'mock-signature-s1-002', 'GPS', (SELECT id FROM gps_devices WHERE device_code = 'GPS-TEST-STUDENT-001')),
  ('eeeeeeee-0000-4000-8000-000000000007', 9.00, 'cccccccc-0000-4000-8000-000000000004', 75, 'eeeeeeee-1000-4000-8000-000000000007', 'MQTT', 21.035500, 105.846900, 'mock-nonce-s1-003', NOW() - INTERVAL '20 minutes', NOW() - INTERVAL '20 minutes', 3, 84, 'mock-signature-s1-003', 'GPS', (SELECT id FROM gps_devices WHERE device_code = 'GPS-TEST-STUDENT-001')),
  ('eeeeeeee-0000-4000-8000-000000000008', 6.00, 'cccccccc-0000-4000-8000-000000000004', 73, 'eeeeeeee-1000-4000-8000-000000000008', 'REST', 21.036200, 105.845100, 'mock-nonce-s1-004', NOW() - INTERVAL '5 minutes',  NOW() - INTERVAL '5 minutes',  4, 90, 'mock-signature-s1-004', 'GPS', (SELECT id FROM gps_devices WHERE device_code = 'GPS-TEST-STUDENT-001'))
ON CONFLICT (id) DO UPDATE
SET accuracy_meters = EXCLUDED.accuracy_meters,
    assignment_id = EXCLUDED.assignment_id,
    battery_level = EXCLUDED.battery_level,
    event_id = EXCLUDED.event_id,
    ingestion_source = EXCLUDED.ingestion_source,
    latitude = EXCLUDED.latitude,
    longitude = EXCLUDED.longitude,
    nonce_hash = EXCLUDED.nonce_hash,
    received_at = EXCLUDED.received_at,
    recorded_at = EXCLUDED.recorded_at,
    sequence_no = EXCLUDED.sequence_no,
    signal_quality = EXCLUDED.signal_quality,
    signature_hash = EXCLUDED.signature_hash,
    source_type = EXCLUDED.source_type,
    device_id = EXCLUDED.device_id;

-- ------------------------------------------------------------
-- 5. Ingestion logs
-- ------------------------------------------------------------
INSERT INTO telemetry_ingestion_logs (
  id, device_code, ingestion_source, topic, payload_json, payload_hash,
  signature_hash, nonce_hash, validation_status, failure_code,
  failure_message, telemetry_event_id, ip_address, user_agent, received_at
)
VALUES
  ('ffffffff-0000-4000-8000-000000000001', 'GPS-TEST-001', 'REST', NULL, '{"lat":21.030120,"lng":105.850900,"battery":84}'::jsonb, 'mock-payload-hash-v1-002', 'mock-signature-v1-002', 'mock-nonce-v1-002', 'ACCEPTED', NULL, NULL, 'eeeeeeee-0000-4000-8000-000000000002', '127.0.0.1', 'tracking-seed', NOW() - INTERVAL '1 minute'),
  ('ffffffff-0000-4000-8000-000000000002', 'GPS-TEST-003', 'MQTT', 'tracking/GPS-TEST-003/telemetry', '{"lat":21.037074,"lng":105.833819,"battery":12}'::jsonb, 'mock-payload-hash-v3-001', 'mock-signature-v3-001', 'mock-nonce-v3-001', 'ACCEPTED', NULL, NULL, 'eeeeeeee-0000-4000-8000-000000000004', NULL, 'tracking-seed', NOW() - INTERVAL '4 minutes'),
  ('ffffffff-0000-4000-8000-000000000003', 'GPS-TEST-STUDENT-001', 'REST', NULL, '{"lat":21.036200,"lng":105.845100,"battery":73}'::jsonb, 'mock-payload-hash-s1-004', 'mock-signature-s1-004', 'mock-nonce-s1-004', 'ACCEPTED', NULL, NULL, 'eeeeeeee-0000-4000-8000-000000000008', '127.0.0.1', 'tracking-seed', NOW() - INTERVAL '5 minutes')
ON CONFLICT (id) DO UPDATE
SET device_code = EXCLUDED.device_code,
    ingestion_source = EXCLUDED.ingestion_source,
    topic = EXCLUDED.topic,
    payload_json = EXCLUDED.payload_json,
    payload_hash = EXCLUDED.payload_hash,
    signature_hash = EXCLUDED.signature_hash,
    nonce_hash = EXCLUDED.nonce_hash,
    validation_status = EXCLUDED.validation_status,
    failure_code = EXCLUDED.failure_code,
    failure_message = EXCLUDED.failure_message,
    telemetry_event_id = EXCLUDED.telemetry_event_id,
    ip_address = EXCLUDED.ip_address,
    user_agent = EXCLUDED.user_agent,
    received_at = EXCLUDED.received_at;

-- ------------------------------------------------------------
-- 6. Sample audit events
-- API calls will append real audit rows after you test.
-- ------------------------------------------------------------
INSERT INTO tracking_audit_events (
  id, actor_account_id, actor_role, operation_plan_id, target_type, target_id,
  assignment_id, action, reason, result, request_id, created_at
)
VALUES
  ('aaaaaaaa-1000-4000-8000-000000000001', '11111111-2000-4000-8000-000000000001', 'SCHOOL_REPRESENTATIVE', 'aaaaaaaa-0000-4000-8000-000000000001', 'VEHICLE', 'dddddddd-0000-4000-8000-000000000001', 'cccccccc-0000-4000-8000-000000000001', 'VIEW_LOCATION', 'Seed sample location view', 'ALLOWED', 'seed-location-view', NOW() - INTERVAL '10 minutes'),
  ('aaaaaaaa-1000-4000-8000-000000000002', '11111111-2000-4000-8000-000000000001', 'SCHOOL_REPRESENTATIVE', 'aaaaaaaa-0000-4000-8000-000000000001', 'SELECTED_STUDENT', '22222222-0000-4000-8000-000000000001', 'cccccccc-0000-4000-8000-000000000004', 'VIEW_SELECTED_STUDENT_LAST_KNOWN', 'Seed sample selected-student last-known view', 'ALLOWED', 'seed-selected-last-known', NOW() - INTERVAL '8 minutes'),
  ('aaaaaaaa-1000-4000-8000-000000000003', '11111111-2000-4000-8000-000000000001', 'SCHOOL_REPRESENTATIVE', 'aaaaaaaa-0000-4000-8000-000000000001', 'SELECTED_STUDENT', '22222222-0000-4000-8000-000000000001', 'cccccccc-0000-4000-8000-000000000004', 'VIEW_SELECTED_STUDENT_TRAIL', 'Seed sample selected-student trail view', 'ALLOWED', 'seed-selected-trail', NOW() - INTERVAL '6 minutes')
ON CONFLICT (id) DO UPDATE
SET actor_account_id = EXCLUDED.actor_account_id,
    actor_role = EXCLUDED.actor_role,
    operation_plan_id = EXCLUDED.operation_plan_id,
    target_type = EXCLUDED.target_type,
    target_id = EXCLUDED.target_id,
    assignment_id = EXCLUDED.assignment_id,
    action = EXCLUDED.action,
    reason = EXCLUDED.reason,
    result = EXCLUDED.result,
    request_id = EXCLUDED.request_id,
    created_at = EXCLUDED.created_at;

COMMIT;

-- ------------------------------------------------------------
-- Smoke-check query
-- ------------------------------------------------------------
SELECT
  ta.id AS assignment_id,
  ta.target_type,
  ta.target_id,
  gd.device_code,
  gd.tracker_state,
  latest.latitude,
  latest.longitude,
  latest.battery_level,
  latest.recorded_at
FROM tracker_assignments ta
JOIN gps_devices gd ON gd.id = ta.device_id
LEFT JOIN LATERAL (
  SELECT te.*
  FROM telemetry_events te
  WHERE te.assignment_id = ta.id
  ORDER BY te.recorded_at DESC
  LIMIT 1
) latest ON true
WHERE ta.operation_plan_id = 'aaaaaaaa-0000-4000-8000-000000000001'
  AND ta.active = true
ORDER BY ta.target_type, gd.device_code;
