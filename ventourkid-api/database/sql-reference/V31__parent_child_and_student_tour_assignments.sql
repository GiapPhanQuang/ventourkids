-- Minimal pilot table for PARENT_ASSIGNED_TOURS data tool (ADR-01 parent_child_links).
-- Tour assignments are resolved from the canonical booking_roster_students table.
CREATE TABLE IF NOT EXISTS parent_child_links (
    id UUID PRIMARY KEY,
    parent_profile_id UUID NOT NULL,
    student_id UUID NOT NULL,
    student_display_name VARCHAR(150) NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'VERIFIED',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_parent_child_links_parent_profile
        FOREIGN KEY (parent_profile_id) REFERENCES parent_profiles (id) ON DELETE CASCADE,
    CONSTRAINT uq_parent_child_link UNIQUE (parent_profile_id, student_id)
);

CREATE INDEX IF NOT EXISTS idx_parent_child_links_parent ON parent_child_links (parent_profile_id);
