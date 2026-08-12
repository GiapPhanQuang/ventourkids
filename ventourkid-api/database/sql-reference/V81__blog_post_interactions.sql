-- V81__blog_post_interactions.sql
-- Like/comment cho bài blog, cùng cấu trúc jsonb với tour_media.interactions:
--   {"likes": [{"accountId": "...", "likedAt": "..."}],
--    "comments": [{"id": "...", "accountId": "...", "authorName": "...", "content": "...", "createdAt": "..."}]}
-- Lượt thích tính theo account (mỗi account tối đa một lượt), không phải cờ bật/tắt trên bài viết.
-- Safe to re-run.

ALTER TABLE blog_posts
    ADD COLUMN IF NOT EXISTS interactions jsonb NOT NULL DEFAULT '{}'::jsonb;

UPDATE blog_posts
SET interactions = '{}'::jsonb
WHERE interactions IS NULL;
