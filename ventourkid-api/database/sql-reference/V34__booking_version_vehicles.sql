-- V34 — Nhiều loại xe trong một đề xuất (ADR-BOOKING-multiple-vehicle-types-in-proposal, Option B).
-- ddl-auto: none → tạo bảng con TAY. Idempotent. Chạy xong RESTART BE.
--
-- Một chuyến có thể đặt nhiều xe khác loại (vd 2 xe 45 chỗ cho HS + 1 xe 16 chỗ cho giáo viên).
-- 2 cột cũ booking_versions.number_of_vehicles / vehicle_type GIỮ LẠI (deprecated): code mới ghi
-- lại chúng = tổng số lượng + tóm tắt để template còn dùng {{so_xe}}/{{loai_xe}} và dữ liệu cũ đọc được.

CREATE TABLE IF NOT EXISTS booking_version_vehicles (
    id                 UUID PRIMARY KEY,
    booking_version_id UUID         NOT NULL REFERENCES booking_versions (id) ON DELETE CASCADE,
    vehicle_type       VARCHAR(100) NOT NULL,
    quantity           INT          NOT NULL,
    note               VARCHAR(300),
    sort_order         INT          NOT NULL DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_booking_version_vehicles_version
    ON booking_version_vehicles (booking_version_id, sort_order);
