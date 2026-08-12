-- V80__media_publish_without_review.sql
-- Bỏ bước duyệt trước khi hiển thị: media upload lên là thấy ngay (TourMediaService đặt
-- status APPROVED khi tạo). Những media đang PENDING_REVIEW từ luồng cũ sẽ không bao giờ
-- được duyệt nữa vì hàng chờ không còn ai xử lý, nên phải chuyển sang APPROVED để không
-- bị ẩn vĩnh viễn.
-- Không đụng tới HIDDEN/REJECTED/DELETED: đó là các quyết định hậu kiểm đã có chủ đích.
-- Safe to re-run.

UPDATE tour_media
SET status = 'APPROVED',
    updated_at = NOW()
WHERE status = 'PENDING_REVIEW';
