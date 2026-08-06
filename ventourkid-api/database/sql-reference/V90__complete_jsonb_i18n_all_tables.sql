-- V90__complete_jsonb_i18n_all_tables.sql
-- Native PostgreSQL JSONB columns & 3-Language Seed Translations (vi, en, ko) for Operation Plans, Checkpoints, Incidents, and System Policies

-- 1. Add JSONB columns for Operation Plans
ALTER TABLE operation_plans ADD COLUMN IF NOT EXISTS plan_name_i18n JSONB DEFAULT '{}'::jsonb;
ALTER TABLE operation_plans ADD COLUMN IF NOT EXISTS notes_i18n JSONB DEFAULT '{}'::jsonb;

-- 2. Add JSONB columns for Operation Checkpoints
ALTER TABLE operation_checkpoints ADD COLUMN IF NOT EXISTS checkpoint_name_i18n JSONB DEFAULT '{}'::jsonb;
ALTER TABLE operation_checkpoints ADD COLUMN IF NOT EXISTS location_name_i18n JSONB DEFAULT '{}'::jsonb;
ALTER TABLE operation_checkpoints ADD COLUMN IF NOT EXISTS instruction_i18n JSONB DEFAULT '{}'::jsonb;

-- 3. Add JSONB columns for Incident Reports
ALTER TABLE incident_reports ADD COLUMN IF NOT EXISTS summary_i18n JSONB DEFAULT '{}'::jsonb;
ALTER TABLE incident_reports ADD COLUMN IF NOT EXISTS description_i18n JSONB DEFAULT '{}'::jsonb;

-- 4. Add JSONB columns for System Policies
ALTER TABLE system_policies ADD COLUMN IF NOT EXISTS policy_name_i18n JSONB DEFAULT '{}'::jsonb;
ALTER TABLE system_policies ADD COLUMN IF NOT EXISTS content_i18n JSONB DEFAULT '{}'::jsonb;

-- 5. Add JSONB columns for Tour Closing Checklists
ALTER TABLE tour_closing_checklists ADD COLUMN IF NOT EXISTS checklist_name_i18n JSONB DEFAULT '{}'::jsonb;


-- ==================================================================
-- POPULATE 3-LANGUAGE TRANSLATIONS (vi, en, ko) FOR EXISTING DATA
-- ==================================================================

-- 1. Operation Plans
DO $$
BEGIN
  IF EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = 'public' AND table_name = 'operation_plans' AND column_name = 'booking_id'
  ) AND EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = 'public' AND table_name = 'bookings' AND column_name = 'tour_package_id'
  ) AND EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = 'public' AND table_name = 'tour_packages' AND column_name = 'name'
  ) THEN
    UPDATE operation_plans op
    SET plan_name_i18n = CASE
          WHEN tp.name ILIKE '%Lăng Bác%' OR tp.name ILIKE '%Lang Bac%' THEN
            '{"vi": "Kế hoạch Tour Lăng Bác", "en": "Ho Chi Minh Mausoleum Tour Plan", "ko": "호치민 묘소 투어 계획"}'::jsonb
          WHEN tp.name ILIKE '%Thủ Lệ%' OR tp.name ILIKE '%Thu Le%' THEN
            '{"vi": "Kế hoạch Tour Vườn thú Thủ Lệ", "en": "Thu Le Zoo Tour Plan", "ko": "투레 동물원 투어 계획"}'::jsonb
          WHEN tp.name IS NOT NULL THEN
            jsonb_build_object('vi', tp.name, 'en', tp.name, 'ko', tp.name)
          ELSE '{}'::jsonb
        END
    FROM bookings b
    LEFT JOIN tour_packages tp ON tp.id = b.tour_package_id
    WHERE b.id = op.booking_id;
  END IF;

  IF EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = 'public' AND table_name = 'operation_plans' AND column_name = 'booking_version_id'
  ) AND EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = 'public' AND table_name = 'booking_versions' AND column_name = 'other_info'
  ) THEN
    UPDATE operation_plans op
    SET notes_i18n = CASE
          WHEN bv.other_info IS NOT NULL THEN
            jsonb_build_object('vi', bv.other_info, 'en', bv.other_info, 'ko', bv.other_info)
          ELSE '{}'::jsonb
        END
    FROM booking_versions bv
    WHERE bv.id = op.booking_version_id;
  END IF;
END $$;


-- 2. Operation Checkpoints
UPDATE operation_checkpoints
SET checkpoint_name_i18n = CASE
      WHEN name ILIKE '%Đón tại%' OR name ILIKE '%don tai%' THEN
        '{"vi": "Điểm đón tại trường", "en": "School Pickup Checkpoint", "ko": "학교 픽업 체크포인트"}'::jsonb
      WHEN name ILIKE '%Đến điểm%' OR name ILIKE '%den diem%' THEN
        '{"vi": "Điểm đến tham quan", "en": "Destination Arrival Checkpoint", "ko": "목적지 도착 체크포인트"}'::jsonb
      WHEN name ILIKE '%Tập trung%' OR name ILIKE '%tap trung%' THEN
        '{"vi": "Điểm tập trung lên xe", "en": "Bus Boarding Assembly Checkpoint", "ko": "버스 탑승 집합 체크포인트"}'::jsonb
      WHEN name ILIKE '%Trả tại%' OR name ILIKE '%tra tai%' THEN
        '{"vi": "Điểm trả học sinh", "en": "School Drop-off Checkpoint", "ko": "학교 하차 체크포인트"}'::jsonb
      WHEN name IS NOT NULL THEN
        jsonb_build_object('vi', name, 'en', name, 'ko', name)
      ELSE '{}'::jsonb
    END,
    instruction_i18n = CASE
      WHEN description IS NOT NULL THEN
        jsonb_build_object('vi', description, 'en', description, 'ko', description)
      ELSE '{}'::jsonb
    END;


-- 3. Incident Reports
UPDATE incident_reports
SET summary_i18n = CASE
      WHEN title ILIKE '%đau bụng%' OR title ILIKE '%dau bung%' THEN
        '{"vi": "Học sinh bị đau bụng", "en": "Student stomach ache incident", "ko": "학생 복통 발생"}'::jsonb
      WHEN title ILIKE '%muộn%' OR title ILIKE '%muon%' THEN
        '{"vi": "Xe đến muộn so với kế hoạch", "en": "Vehicle arrival delay", "ko": "차량 도착 지연"}'::jsonb
      WHEN title ILIKE '%lạc%' OR title ILIKE '%lac%' THEN
        '{"vi": "Học sinh tách đoàn tạm thời", "en": "Student temporarily separated", "ko": "학생 일시 이탈"}'::jsonb
      WHEN title IS NOT NULL THEN
        jsonb_build_object('vi', title, 'en', title, 'ko', title)
      ELSE '{}'::jsonb
    END,
    description_i18n = CASE
      WHEN description IS NOT NULL THEN
        jsonb_build_object('vi', description, 'en', description, 'ko', description)
      ELSE '{}'::jsonb
    END;


-- 4. System Policies
UPDATE system_policies
SET policy_name_i18n = CASE
      WHEN name ILIKE '%GPS%' THEN
        '{"vi": "Chính sách theo dõi GPS xe và học sinh", "en": "Vehicle & Student GPS Tracking Policy", "ko": "차량 및 학생 GPS 추적 정책"}'::jsonb
      WHEN name ILIKE '%Media%' OR name ILIKE '%Hình ảnh%' OR name ILIKE '%Hinh anh%' THEN
        '{"vi": "Chính sách sử dụng hình ảnh và livestream", "en": "Media & Livestream Usage Policy", "ko": "미디어 및 라이브 스트리밍 이용 정책"}'::jsonb
      WHEN name ILIKE '%Bảo mật%' OR name ILIKE '%Bao mat%' OR name ILIKE '%Privacy%' THEN
        '{"vi": "Chính sách bảo mật thông tin và quyền riêng tư", "en": "Privacy & Data Protection Policy", "ko": "개인정보 처리방침 및 데이터 보호"}'::jsonb
      WHEN name IS NOT NULL THEN
        jsonb_build_object('vi', name, 'en', name, 'ko', name)
      ELSE '{}'::jsonb
    END,
    content_i18n = CASE
      WHEN description IS NOT NULL THEN
        jsonb_build_object('vi', description, 'en', description, 'ko', description)
      WHEN value_text IS NOT NULL THEN
        jsonb_build_object('vi', value_text, 'en', value_text, 'ko', value_text)
      ELSE '{}'::jsonb
    END;


-- 5. Tour Closing Checklists
UPDATE tour_closing_checklists
SET checklist_name_i18n = '{"vi": "Checklist đóng Tour VentourKids", "en": "VentourKids Tour Closing Checklist", "ko": "벤투어키즈 투어 종료 체크리스트"}'::jsonb;
