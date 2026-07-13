-- V32 — Backfill bookings.school_id từ profile người đại diện (seat+snapshot, thảo luận 2026-07-12).
-- Lý do: booking mang school_id (party — quan hệ pháp lý với TRƯỜNG); RosterAuthorizationService
-- authorize upload roster bằng cột này → booking cũ (school_id NULL) sẽ bị 403 dù school rep hợp lệ.
-- Code mới đã tự set school_id lúc tạo booking; script này chỉ dọn dữ liệu cũ.
-- ⚠️ CHẠY TAY trên dev DB (ddl-auto không backfill). Đã gộp vào V33 §6 — chạy V33 thì bỏ qua file này.

UPDATE bookings b
SET school_id = p.school_id
FROM school_representative_profiles p
WHERE b.school_representative_profile_id = p.id
  AND b.school_id IS NULL;
