-- Cập nhật bảng bookings
ALTER TABLE bookings
ADD COLUMN expected_teacher_count INT NOT NULL DEFAULT 0,
ADD COLUMN expected_parent_count INT NOT NULL DEFAULT 0;

-- Cập nhật bảng booking_versions
ALTER TABLE booking_versions
ADD COLUMN number_of_teachers INT NOT NULL DEFAULT 0,
ADD COLUMN number_of_parents INT NOT NULL DEFAULT 0;
