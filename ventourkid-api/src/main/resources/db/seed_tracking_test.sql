-- ============================================================
-- TRACKING TEST SEED DATA
-- Dùng để test luồng tracking trên Web UI
-- Chạy trực tiếp trên Supabase / PostgreSQL
-- ============================================================

-- UUIDs cố định để dễ test
-- operation_plan_id: aaaaaaaa-0000-0000-0000-000000000001
-- device_1:          bbbbbbbb-0000-0000-0000-000000000001
-- device_2:          bbbbbbbb-0000-0000-0000-000000000002
-- device_3:          bbbbbbbb-0000-0000-0000-000000000003
-- assignment_1:      cccccccc-0000-0000-0000-000000000001
-- assignment_2:      cccccccc-0000-0000-0000-000000000002
-- assignment_3:      cccccccc-0000-0000-0000-000000000003

-- ============================================================
-- BƯỚC 1: Tạo GPS Devices
-- ============================================================
INSERT INTO gps_devices (id, device_code, credential_ref, credential_status, tracker_state, created_at, updated_at, last_seen_at)
VALUES
  ('bbbbbbbb-0000-0000-0000-000000000001', 'GPS-TEST-001', 'cred-ref-001', 'ACTIVE', 'ACTIVE',     NOW(), NOW(), NOW()),
  ('bbbbbbbb-0000-0000-0000-000000000002', 'GPS-TEST-002', 'cred-ref-002', 'ACTIVE', 'STALE',      NOW(), NOW(), NOW() - INTERVAL '15 minutes'),
  ('bbbbbbbb-0000-0000-0000-000000000003', 'GPS-TEST-003', 'cred-ref-003', 'ACTIVE', 'LOW_BATTERY', NOW(), NOW(), NOW() - INTERVAL '5 minutes')
ON CONFLICT (device_code) DO UPDATE
  SET tracker_state = EXCLUDED.tracker_state,
      updated_at    = NOW();

-- ============================================================
-- BƯỚC 2: Tạo Tracker Assignments (gắn device vào operation plan)
-- ============================================================
INSERT INTO tracker_assignments (id, device_id, target_type, target_id, operation_plan_id, active, replaced, school_confirmed_authorization, assigned_at, created_at, updated_at)
VALUES
  (
    'cccccccc-0000-0000-0000-000000000001',
    'bbbbbbbb-0000-0000-0000-000000000001',
    'VEHICLE',
    'dddddddd-0000-0000-0000-000000000001',
    'aaaaaaaa-0000-0000-0000-000000000001',
    true, false, true, NOW(), NOW(), NOW()
  ),
  (
    'cccccccc-0000-0000-0000-000000000002',
    'bbbbbbbb-0000-0000-0000-000000000002',
    'VEHICLE',
    'dddddddd-0000-0000-0000-000000000002',
    'aaaaaaaa-0000-0000-0000-000000000001',
    true, false, true, NOW(), NOW(), NOW()
  ),
  (
    'cccccccc-0000-0000-0000-000000000003',
    'bbbbbbbb-0000-0000-0000-000000000003',
    'VEHICLE',
    'dddddddd-0000-0000-0000-000000000003',
    'aaaaaaaa-0000-0000-0000-000000000001',
    true, false, true, NOW(), NOW(), NOW()
  )
ON CONFLICT (id) DO UPDATE
  SET operation_plan_id = EXCLUDED.operation_plan_id,
      active            = EXCLUDED.active,
      updated_at        = NOW();

-- ============================================================
-- BƯỚC 3: Tạo Telemetry Events (vị trí GPS - Hà Nội)
-- Xe 1 (ACTIVE)     - Hồ Hoàn Kiếm
-- Xe 2 (STALE)      - Văn Miếu
-- Xe 3 (LOW_BATTERY)- Lăng Bác
-- ============================================================
INSERT INTO telemetry_events (
  id, device_id, assignment_id, event_id, sequence_no,
  nonce_hash, signature_hash,
  latitude, longitude, accuracy_meters,
  source_type, battery_level, signal_quality,
  recorded_at, received_at, ingestion_source
)
VALUES
  -- Xe 1: ACTIVE - Hồ Hoàn Kiếm (21.028511, 105.852598)
  (
    gen_random_uuid(),
    'bbbbbbbb-0000-0000-0000-000000000001',
    'cccccccc-0000-0000-0000-000000000001',
    gen_random_uuid(), 1,
    'nonce-hash-001-aabbccdd', 'sig-hash-001-aabbccdd',
    21.028511, 105.852598, 5.0,
    'GPS', 85, 90,
    NOW(), NOW(), 'REST'
  ),
  -- Xe 2: STALE - Văn Miếu (21.027763, 105.835730)
  (
    gen_random_uuid(),
    'bbbbbbbb-0000-0000-0000-000000000002',
    'cccccccc-0000-0000-0000-000000000002',
    gen_random_uuid(), 1,
    'nonce-hash-002-aabbccdd', 'sig-hash-002-aabbccdd',
    21.027763, 105.835730, 8.0,
    'GPS', 60, 75,
    NOW() - INTERVAL '12 minutes', NOW() - INTERVAL '12 minutes', 'REST'
  ),
  -- Xe 3: LOW_BATTERY - Lăng Bác (21.037074, 105.833819)
  (
    gen_random_uuid(),
    'bbbbbbbb-0000-0000-0000-000000000003',
    'cccccccc-0000-0000-0000-000000000003',
    gen_random_uuid(), 1,
    'nonce-hash-003-aabbccdd', 'sig-hash-003-aabbccdd',
    21.037074, 105.833819, 10.0,
    'GPS', 12, 80,
    NOW() - INTERVAL '3 minutes', NOW() - INTERVAL '3 minutes', 'REST'
  );

-- ============================================================
-- KIỂM TRA KẾT QUẢ
-- Sau khi chạy, dùng Operation Plan ID dưới đây để test:
--   aaaaaaaa-0000-0000-0000-000000000001
-- ============================================================
SELECT
  ta.id AS assignment_id,
  gd.device_code,
  gd.tracker_state,
  te.latitude,
  te.longitude,
  te.battery_level,
  te.recorded_at
FROM tracker_assignments ta
JOIN gps_devices gd ON gd.id = ta.device_id
LEFT JOIN LATERAL (
  SELECT * FROM telemetry_events
  WHERE assignment_id = ta.id
  ORDER BY recorded_at DESC LIMIT 1
) te ON true
WHERE ta.operation_plan_id = 'aaaaaaaa-0000-0000-0000-000000000001'
  AND ta.active = true;
