-- V88__jsonb_field_translations.sql
-- Native PostgreSQL JSONB columns & 3-Language Seed Translations (vi, en, ko)

-- 1. Add JSONB columns to entities
ALTER TABLE tour_packages ADD COLUMN IF NOT EXISTS name_i18n JSONB DEFAULT '{}'::jsonb;
ALTER TABLE tour_packages ADD COLUMN IF NOT EXISTS target_grade_i18n JSONB DEFAULT '{}'::jsonb;
ALTER TABLE tour_packages ADD COLUMN IF NOT EXISTS description_i18n JSONB DEFAULT '{}'::jsonb;

ALTER TABLE destinations ADD COLUMN IF NOT EXISTS name_i18n JSONB DEFAULT '{}'::jsonb;
ALTER TABLE destinations ADD COLUMN IF NOT EXISTS address_i18n JSONB DEFAULT '{}'::jsonb;

ALTER TABLE activity_templates ADD COLUMN IF NOT EXISTS name_i18n JSONB DEFAULT '{}'::jsonb;
ALTER TABLE activity_templates ADD COLUMN IF NOT EXISTS description_i18n JSONB DEFAULT '{}'::jsonb;
ALTER TABLE activity_templates ADD COLUMN IF NOT EXISTS learning_objective_i18n JSONB DEFAULT '{}'::jsonb;

ALTER TABLE blog_posts ADD COLUMN IF NOT EXISTS title_i18n JSONB DEFAULT '{}'::jsonb;
ALTER TABLE blog_posts ADD COLUMN IF NOT EXISTS excerpt_i18n JSONB DEFAULT '{}'::jsonb;
ALTER TABLE blog_posts ADD COLUMN IF NOT EXISTS content_i18n JSONB DEFAULT '{}'::jsonb;


-- 2. Populate 3-language JSONB content for Destinations
UPDATE destinations
SET name_i18n = CASE
      WHEN destination_name ILIKE '%Lăng Bác%' OR destination_name ILIKE '%Lang Bac%' THEN
        '{"vi": "Lăng Bác", "en": "Ho Chi Minh Mausoleum", "ko": "호치민 묘소"}'::jsonb
      WHEN destination_name ILIKE '%Thủ Lệ%' OR destination_name ILIKE '%Thu Le%' THEN
        '{"vi": "Vườn thú Thủ Lệ", "en": "Thu Le Zoo & Park", "ko": "투레 동물원 및 공원"}'::jsonb
      WHEN destination_name ILIKE '%Cao Phong%' THEN
        '{"vi": "Trường THPT Cao Phong", "en": "Cao Phong High School", "ko": "까오퐁 고등학교"}'::jsonb
      ELSE
        jsonb_build_object('vi', destination_name, 'en', destination_name, 'ko', destination_name)
    END,
    address_i18n = CASE
      WHEN address ILIKE '%Hùng Vương%' THEN
        '{"vi": "1 Hùng Vương, Điện Biên, Ba Đình, Hà Nội", "en": "1 Hung Vuong St, Dien Bien, Ba Dinh, Hanoi", "ko": "하노이 바딘구 디엔비엔 흥브엉 1번지"}'::jsonb
      WHEN address ILIKE '%Bưởi%' THEN
        '{"vi": "Đ. Bưởi, Giảng Võ, Hà Nội 100000", "en": "Buoi St, Giang Vo, Hanoi 100000", "ko": "하노이 지앙보 부오이 길 100000"}'::jsonb
      WHEN address IS NOT NULL THEN
        jsonb_build_object('vi', address, 'en', address, 'ko', address)
      ELSE '{}'::jsonb
    END;


-- 3. Populate 3-language JSONB content for Activities (activity_templates)
UPDATE activity_templates
SET name_i18n = CASE
      WHEN name ILIKE '%Đến Lăng Bác%' OR name ILIKE '%Den Lang Bac%' THEN
        '{"vi": "Đến Lăng Bác", "en": "Arrive at Ho Chi Minh Mausoleum", "ko": "호치민 묘소 도착"}'::jsonb
      WHEN name ILIKE '%Nghe thuyết minh%' OR name ILIKE '%Nghe thuyet minh%' THEN
        '{"vi": "Nghe thuyết minh", "en": "Listen to Guided Commentary", "ko": "역사 해설 듣기"}'::jsonb
      WHEN name ILIKE '%viếng Lăng Bác%' OR name ILIKE '%vieng Lang Bac%' THEN
        '{"vi": "Đi vào viếng Lăng Bác", "en": "Visit Ho Chi Minh Mausoleum", "ko": "호치민 묘소 참배"}'::jsonb
      WHEN name ILIKE '%Lên xe rời%' THEN
        '{"vi": "Lên xe rời Lăng Bác", "en": "Board Bus & Depart Mausoleum", "ko": "버스타고 묘소 출발"}'::jsonb
      WHEN name ILIKE '%vườn thú%' OR name ILIKE '%vuon thu%' THEN
        '{"vi": "Đi chơi vườn thú", "en": "Visit Thu Le Zoo", "ko": "투레 동물원 관람"}'::jsonb
      WHEN name ILIKE '%trở về%' OR name ILIKE '%tro ve%' THEN
        '{"vi": "Từ Vườn Thú trở về", "en": "Return from Zoo", "ko": "동물원에서 복귀"}'::jsonb
      WHEN name ILIKE '%Đón tại trường%' OR name ILIKE '%don tai truong%' THEN
        '{"vi": "Đến đón tại trường", "en": "School Pickup", "ko": "학교 픽업"}'::jsonb
      WHEN name ILIKE '%Trả học sinh%' OR name ILIKE '%tra hoc sinh%' THEN
        '{"vi": "Trả học sinh tại trường", "en": "School Drop-off", "ko": "학교 하차"}'::jsonb
      ELSE
        jsonb_build_object('vi', name, 'en', name, 'ko', name)
    END,
    description_i18n = CASE
      WHEN detail ILIKE '%xuống xe tập trung%' THEN
        '{"vi": "Đến Lăng Bác, xuống xe tập trung", "en": "Arrive at Mausoleum, disembark and assemble", "ko": "묘소 도착 후 하차 및 집합"}'::jsonb
      WHEN detail ILIKE '%quảng trường%' THEN
        '{"vi": "Nghe thuyết minh ở sân quảng trường", "en": "Listen to historical commentary at the square", "ko": "광장에서 역사 해설 듣기"}'::jsonb
      WHEN detail ILIKE '%thắp hương%' THEN
        '{"vi": "Xếp hàng đi thăm Bác, sau đó thắp hương", "en": "Line up to visit President Ho Chi Minh and pay respects", "ko": "줄을 서서 참배 및 헌화"}'::jsonb
      WHEN detail ILIKE '%chào tạm biệt%' THEN
        '{"vi": "Tập trung điểm danh lên xe, chào tạm biệt Lăng Bác.", "en": "Take attendance, board the bus, and depart from the Mausoleum.", "ko": "출석 확인 후 버스 탑승 및 출발"}'::jsonb
      WHEN detail IS NOT NULL THEN
        jsonb_build_object('vi', detail, 'en', detail, 'ko', detail)
      ELSE '{}'::jsonb
    END;


-- 4. Populate 3-language JSONB content for Tour Packages
UPDATE tour_packages
SET name_i18n = CASE
      WHEN name ILIKE '%Lăng Bác%' OR name ILIKE '%Lang Bac%' THEN
        '{"vi": "Hành trình Lịch sử Lăng Bác", "en": "Historical Tour: Ho Chi Minh Mausoleum", "ko": "역사 탐방: 호치민 묘소"}'::jsonb
      WHEN name ILIKE '%Thủ Lệ%' OR name ILIKE '%Thu Le%' THEN
        '{"vi": "Khám phá Vườn Thú Thủ Lệ", "en": "Discover Thu Le Zoo", "ko": "투레 동물원 탐험"}'::jsonb
      ELSE
        jsonb_build_object('vi', name, 'en', name, 'ko', name)
    END,
    target_grade_i18n = CASE
      WHEN target_grade IS NOT NULL THEN
        '{"vi": "Khối 1 - Khối 12", "en": "Grade 1 - Grade 12", "ko": "1학년 - 12학년"}'::jsonb
      ELSE '{}'::jsonb
    END,
    description_i18n = CASE
      WHEN description IS NOT NULL THEN
        jsonb_build_object('vi', description, 'en', description, 'ko', description)
      ELSE '{}'::jsonb
    END;


-- 5. Populate 3-language JSONB content for Blog Posts
UPDATE blog_posts
SET title_i18n = jsonb_build_object('vi', title, 'en', title, 'ko', title),
    excerpt_i18n = CASE WHEN excerpt IS NOT NULL THEN jsonb_build_object('vi', excerpt, 'en', excerpt, 'ko', excerpt) ELSE '{}'::jsonb END,
    content_i18n = CASE WHEN content IS NOT NULL THEN jsonb_build_object('vi', content, 'en', content, 'ko', content) ELSE '{}'::jsonb END;
