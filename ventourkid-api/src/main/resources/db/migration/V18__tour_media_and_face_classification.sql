CREATE TABLE tour_media (
    id UUID PRIMARY KEY,
    tour_id UUID NOT NULL,
    activity_id UUID,
    checkpoint_id UUID,
    group_id UUID,
    uploader_account_id UUID NOT NULL,
    uploader_role VARCHAR(64) NOT NULL,
    document_metadata_id UUID NOT NULL,
    media_type VARCHAR(16) NOT NULL,
    status VARCHAR(32) NOT NULL,
    caption VARCHAR(500),
    rejection_reason VARCHAR(500),
    face_processing_status VARCHAR(32) NOT NULL DEFAULT 'NOT_REQUIRED',
    face_processing_error VARCHAR(500),
    reviewed_by_account_id UUID,
    reviewed_at TIMESTAMP WITH TIME ZONE,
    captured_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_tour_media_uploader FOREIGN KEY (uploader_account_id) REFERENCES accounts(id),
    CONSTRAINT fk_tour_media_document FOREIGN KEY (document_metadata_id) REFERENCES document_metadata(id),
    CONSTRAINT fk_tour_media_reviewer FOREIGN KEY (reviewed_by_account_id) REFERENCES accounts(id),
    CONSTRAINT ck_tour_media_type CHECK (media_type IN ('IMAGE', 'VIDEO')),
    CONSTRAINT ck_tour_media_status CHECK (status IN ('PENDING_REVIEW', 'APPROVED', 'REJECTED', 'HIDDEN', 'DELETED')),
    CONSTRAINT ck_tour_media_face_status CHECK (face_processing_status IN ('NOT_REQUIRED', 'PROCESSING', 'COMPLETED', 'FAILED'))
);

CREATE INDEX idx_tour_media_tour_status_created ON tour_media(tour_id, status, created_at DESC);
CREATE INDEX idx_tour_media_uploader_created ON tour_media(uploader_account_id, created_at DESC);

CREATE TABLE media_face_matches (
    id UUID PRIMARY KEY,
    media_id UUID NOT NULL,
    student_id UUID,
    student_display_name VARCHAR(255),
    confidence NUMERIC(6, 5) NOT NULL,
    bounding_box TEXT,
    provider VARCHAR(64) NOT NULL,
    provider_face_id VARCHAR(255),
    match_status VARCHAR(32) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_media_face_matches_media FOREIGN KEY (media_id) REFERENCES tour_media(id) ON DELETE CASCADE,
    CONSTRAINT ck_media_face_match_status CHECK (match_status IN ('MATCHED', 'UNKNOWN', 'LOW_CONFIDENCE'))
);

CREATE INDEX idx_media_face_matches_student ON media_face_matches(student_id, confidence DESC);
CREATE INDEX idx_media_face_matches_media ON media_face_matches(media_id);

CREATE TABLE media_audit_events (
    id UUID PRIMARY KEY,
    media_id UUID NOT NULL,
    actor_account_id UUID NOT NULL,
    action VARCHAR(64) NOT NULL,
    detail VARCHAR(1000),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_media_audit_media FOREIGN KEY (media_id) REFERENCES tour_media(id) ON DELETE CASCADE,
    CONSTRAINT fk_media_audit_actor FOREIGN KEY (actor_account_id) REFERENCES accounts(id)
);

CREATE INDEX idx_media_audit_events_media_created ON media_audit_events(media_id, created_at DESC);

INSERT INTO permissions (id, code, name, description, created_at, updated_at)
VALUES
    ('10000000-0000-4000-8000-000000000018', 'MEDIA_UPLOAD', 'Upload tour media', 'Upload tour photos and videos for moderation', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000019', 'MEDIA_VIEW', 'View approved tour media', 'View approved tour media timeline', NOW(), NOW()),
    ('10000000-0000-4000-8000-000000000020', 'MEDIA_MODERATE', 'Moderate tour media', 'Review, approve, or reject uploaded tour media', NOW(), NOW())
ON CONFLICT (code) DO NOTHING;

WITH grants(role_code, permission_code) AS (
    VALUES
        ('PARENT', 'MEDIA_UPLOAD'),
        ('PARENT', 'MEDIA_VIEW'),
        ('TEACHER', 'MEDIA_UPLOAD'),
        ('TEACHER', 'MEDIA_VIEW'),
        ('TOUR_GUIDE', 'MEDIA_UPLOAD'),
        ('TOUR_GUIDE', 'MEDIA_VIEW'),
        ('TOUR_GUIDE', 'MEDIA_MODERATE'),
        ('TOUR_OPERATOR_STAFF', 'MEDIA_VIEW'),
        ('TOUR_OPERATOR_STAFF', 'MEDIA_MODERATE'),
        ('TOUR_MANAGER', 'MEDIA_VIEW'),
        ('TOUR_MANAGER', 'MEDIA_MODERATE'),
        ('OBSERVER', 'MEDIA_VIEW'),
        ('ADMIN', 'MEDIA_VIEW'),
        ('ADMIN', 'MEDIA_MODERATE')
)
INSERT INTO role_permissions (role_id, permission_id, granted_at)
SELECT r.id, p.id, NOW()
FROM grants g
JOIN roles r ON r.code = g.role_code
JOIN permissions p ON p.code = g.permission_code
ON CONFLICT (role_id, permission_id) DO NOTHING;
