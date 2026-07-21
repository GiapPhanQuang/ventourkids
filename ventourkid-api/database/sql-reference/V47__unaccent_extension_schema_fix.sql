-- V45 tạo extension unaccent nhưng Supabase mặc định cài vào schema khác public (thường là
-- "extensions") — app query "unaccent(text)" không schema-qualify nên không thấy hàm dù extension
-- đã tồn tại: "ERROR: function unaccent(text) does not exist" (2026-07-20, chạy thật gặp lỗi).
-- Di chuyển extension về public — schema này luôn nằm trong search_path mặc định của mọi role,
-- không phụ thuộc việc ai/role nào chạy CREATE EXTENSION lúc trước.
CREATE EXTENSION IF NOT EXISTS unaccent;

DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM pg_extension e
        JOIN pg_namespace n ON n.oid = e.extnamespace
        WHERE e.extname = 'unaccent' AND n.nspname <> 'public'
    ) THEN
        ALTER EXTENSION unaccent SET SCHEMA public;
    END IF;
END $$;
