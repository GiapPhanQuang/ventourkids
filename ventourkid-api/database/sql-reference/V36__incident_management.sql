-- V36__incident_management.sql
-- Epic 17: Incident & Emergency Management
-- UC-INC-01 to UC-INC-06, UC-EMG-01, UC-GUI-03
-- BR-58 (no delete), BR-59 (evidence), BR-101 (severity), BR-102 (auto-escalate), BR-103 (missing student)

-- ─── incident_reports ────────────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS incident_reports (
    id                      UUID PRIMARY KEY,

    -- Cross-context references (no FK — ADR-02)
    tour_id                 UUID            NOT NULL,
    tour_instance_id        UUID,
    reporter_id             UUID            NOT NULL,

    reporter_role           VARCHAR(30)     NOT NULL,   -- ReporterRole enum
    incident_type           VARCHAR(30)     NOT NULL,   -- IncidentType enum
    severity                VARCHAR(20)     NOT NULL,   -- IncidentSeverity enum
    status                  VARCHAR(20)     NOT NULL DEFAULT 'OPEN',  -- IncidentStatus enum

    title                   VARCHAR(300)    NOT NULL,
    description             TEXT,

    -- Actual time of the incident (may differ from created_at in offline reports)
    incident_time           TIMESTAMPTZ     NOT NULL,

    location_text           VARCHAR(500),
    latitude                DOUBLE PRECISION,
    longitude               DOUBLE PRECISION,

    -- JSON array of affected student UUIDs (cross-context soft ref — ADR-02)
    affected_student_ids    TEXT,

    -- EMG-01: auto-attach context for LOST_STUDENT incidents
    last_checkpoint_id      UUID,
    last_tracker_snapshot   TEXT,

    -- Acknowledgement by Tour Manager (UC-INC-03)
    acknowledged_by         UUID,
    acknowledged_at         TIMESTAMPTZ,

    -- Resolution by Tour Manager (UC-INC-05)
    resolved_by             UUID,
    resolved_at             TIMESTAMPTZ,
    resolution_note         TEXT,

    -- Offline sync flag (FR-21, BR-85)
    is_offline_created      BOOLEAN         NOT NULL DEFAULT FALSE,

    created_at              TIMESTAMPTZ     NOT NULL,
    updated_at              TIMESTAMPTZ     NOT NULL
);

-- Index: fetch all incidents for a tour efficiently (most common query)
CREATE INDEX IF NOT EXISTS idx_incident_reports_tour_id
    ON incident_reports (tour_id, created_at DESC);

-- Index: status filter for the management list
CREATE INDEX IF NOT EXISTS idx_incident_reports_status
    ON incident_reports (status, created_at DESC);

-- Index: auto-escalation scheduled task (BR-102)
CREATE INDEX IF NOT EXISTS idx_incident_reports_open_created
    ON incident_reports (status, created_at)
    WHERE status = 'OPEN';

-- Index: reporter self-view
CREATE INDEX IF NOT EXISTS idx_incident_reports_reporter
    ON incident_reports (reporter_id, created_at DESC);

-- ─── incident_evidences ───────────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS incident_evidences (
    id              UUID PRIMARY KEY,

    -- Soft reference to parent report (no FK — records are immutable — BR-58)
    incident_id     UUID            NOT NULL,

    evidence_type   VARCHAR(30)     NOT NULL,   -- EvidenceType enum
    file_url        VARCHAR(1000),
    note_content    TEXT,
    description     VARCHAR(500),

    uploaded_by     UUID            NOT NULL,
    uploaded_at     TIMESTAMPTZ     NOT NULL
);

-- Index: evidence list for a report
CREATE INDEX IF NOT EXISTS idx_incident_evidences_incident_id
    ON incident_evidences (incident_id, uploaded_at ASC);

-- ─── Comments ─────────────────────────────────────────────────────────────────
COMMENT ON TABLE incident_reports IS
    'Incident reports created during field operations (Epic 17). Records are never deleted (BR-58).';

COMMENT ON COLUMN incident_reports.affected_student_ids IS
    'JSON array of student account UUIDs. Cross-context soft reference — no FK (ADR-02).';

COMMENT ON COLUMN incident_reports.last_tracker_snapshot IS
    'JSON snapshot of last tracker telemetry for LOST_STUDENT incidents (UC-EMG-01).';

COMMENT ON COLUMN incident_reports.is_offline_created IS
    'True when submitted from offline mode (FR-21, BR-85). Allows audit of sync delay.';

COMMENT ON TABLE incident_evidences IS
    'Evidence attachments for incident reports (UC-INC-02, BR-59). Never deleted.';
