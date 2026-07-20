-- Tìm trường theo tên không phân biệt dấu tiếng Việt (ManagedSchoolService.search — luồng sale tạo
-- booking OFFLINE cho trường chưa dùng hệ thống). Trước đây LIKE thường ("chứa" + ignore-case) đòi
-- gõ đúng dấu mới ra kết quả. Supabase có sẵn extension unaccent (contrib chuẩn).
CREATE EXTENSION IF NOT EXISTS unaccent;
