-- ============================================================
-- V15__livestream.sql
-- Tạo bảng cho module Livestream
-- Tác giả: KTBMS-MEDIA-IMP-001
-- ============================================================

-- Bảng lưu thông tin từng phiên livestream của Tour Guide
CREATE TABLE livestream_sessions (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tour_id          UUID        NOT NULL,                        -- FK tới bảng tours (khi tồn tại)
    guide_id         UUID        NOT NULL REFERENCES accounts(id),-- Tour Guide đã khởi tạo session
    livekit_room_id  VARCHAR(255) NOT NULL UNIQUE,               -- Room name trên LiveKit Server
    egress_id        VARCHAR(255),                               -- LiveKit Egress job ID (để theo dõi record)
    status           VARCHAR(32)  NOT NULL DEFAULT 'PENDING'
        CONSTRAINT ck_ls_status CHECK (status IN ('PENDING', 'LIVE', 'ENDED', 'ERROR')),
    s3_url           TEXT,                                       -- URL S3 sau khi record hoàn tất
    viewer_count     INTEGER      NOT NULL DEFAULT 0,            -- Số viewer hiện tại (realtime cache)
    started_at       TIMESTAMP WITH TIME ZONE,
    ended_at         TIMESTAMP WITH TIME ZONE,
    created_at       TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at       TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX idx_ls_tour_id    ON livestream_sessions(tour_id);
CREATE INDEX idx_ls_guide_id   ON livestream_sessions(guide_id);
CREATE INDEX idx_ls_status     ON livestream_sessions(status);

-- Bảng lưu tương tác trong phòng livestream (chat, reaction)
CREATE TABLE livestream_interactions (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id   UUID         NOT NULL REFERENCES livestream_sessions(id) ON DELETE CASCADE,
    user_id      UUID         NOT NULL REFERENCES accounts(id),
    type         VARCHAR(32)  NOT NULL
        CONSTRAINT ck_li_type CHECK (type IN ('CHAT', 'REACTION')),
    payload      TEXT         NOT NULL,  -- Nội dung tin nhắn hoặc emoji reaction
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX idx_li_session_id ON livestream_interactions(session_id, created_at DESC);
