ALTER TABLE parent.parent_child_links
    ADD COLUMN IF NOT EXISTS guardian_name VARCHAR(160),
    ADD COLUMN IF NOT EXISTS relationship VARCHAR(60),
    ADD COLUMN IF NOT EXISTS contact_phone VARCHAR(40),
    ADD COLUMN IF NOT EXISTS note TEXT;
