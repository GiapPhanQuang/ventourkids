CREATE TABLE gps_devices (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    device_code VARCHAR(80) NOT NULL UNIQUE,
    credential_ref VARCHAR(160) NOT NULL,
    credential_status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    tracker_state VARCHAR(20) NOT NULL DEFAULT 'UNASSIGNED',
    last_seen_at TIMESTAMPTZ,
    last_authenticated_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_gps_devices_credential_status
        CHECK (credential_status IN ('ACTIVE', 'ROTATED', 'REVOKED', 'EXPIRED')),
    CONSTRAINT chk_gps_devices_tracker_state
        CHECK (tracker_state IN ('UNASSIGNED', 'ACTIVE', 'STALE', 'OFFLINE', 'LOW_BATTERY', 'REPLACED', 'LAST_KNOWN'))
);

CREATE TABLE tracker_assignments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    device_id UUID NOT NULL REFERENCES gps_devices(id),
    target_type VARCHAR(30) NOT NULL,
    target_id UUID NOT NULL,
    operation_plan_id UUID,
    selected_tracker_reason TEXT,
    school_confirmed_authorization BOOLEAN NOT NULL DEFAULT FALSE,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    replaced BOOLEAN NOT NULL DEFAULT FALSE,
    assigned_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    replaced_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_tracker_assignments_target_type
        CHECK (target_type IN ('VEHICLE', 'SELECTED_STUDENT'))
);

CREATE UNIQUE INDEX ux_tracker_assignments_active_device
    ON tracker_assignments(device_id)
    WHERE active = TRUE;

CREATE UNIQUE INDEX ux_tracker_assignments_active_target
    ON tracker_assignments(target_type, target_id)
    WHERE active = TRUE;

CREATE INDEX ix_tracker_assignments_operation_plan
    ON tracker_assignments(operation_plan_id)
    WHERE active = TRUE;

CREATE TABLE telemetry_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    device_id UUID NOT NULL REFERENCES gps_devices(id),
    assignment_id UUID REFERENCES tracker_assignments(id),
    event_id UUID,
    sequence_no BIGINT,
    nonce_hash VARCHAR(96) NOT NULL,
    signature_hash VARCHAR(96) NOT NULL,
    latitude NUMERIC(9, 6) NOT NULL,
    longitude NUMERIC(9, 6) NOT NULL,
    accuracy_meters NUMERIC(8, 2),
    source_type VARCHAR(20) NOT NULL,
    battery_level INTEGER,
    signal_quality INTEGER,
    recorded_at TIMESTAMPTZ NOT NULL,
    received_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    ingestion_source VARCHAR(10) NOT NULL,
    CONSTRAINT chk_telemetry_events_latitude CHECK (latitude BETWEEN -90 AND 90),
    CONSTRAINT chk_telemetry_events_longitude CHECK (longitude BETWEEN -180 AND 180),
    CONSTRAINT chk_telemetry_events_battery CHECK (battery_level IS NULL OR battery_level BETWEEN 0 AND 100),
    CONSTRAINT chk_telemetry_events_ingestion_source CHECK (ingestion_source IN ('REST', 'MQTT'))
);

CREATE UNIQUE INDEX ux_telemetry_events_device_event
    ON telemetry_events(device_id, event_id)
    WHERE event_id IS NOT NULL;

CREATE UNIQUE INDEX ux_telemetry_events_device_recorded_sequence
    ON telemetry_events(device_id, recorded_at, sequence_no)
    WHERE sequence_no IS NOT NULL;

CREATE UNIQUE INDEX ux_telemetry_events_device_nonce
    ON telemetry_events(device_id, nonce_hash);

CREATE INDEX ix_telemetry_events_device_recorded
    ON telemetry_events(device_id, recorded_at DESC);

CREATE INDEX ix_telemetry_events_assignment_recorded
    ON telemetry_events(assignment_id, recorded_at DESC);

CREATE TABLE device_replacement_logs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    old_assignment_id UUID NOT NULL REFERENCES tracker_assignments(id),
    new_assignment_id UUID NOT NULL REFERENCES tracker_assignments(id),
    actor_account_id UUID,
    reason TEXT NOT NULL,
    replaced_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE location_geocode_cache (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    latitude NUMERIC(9, 6) NOT NULL,
    longitude NUMERIC(9, 6) NOT NULL,
    formatted_address TEXT NOT NULL,
    provider VARCHAR(40) NOT NULL,
    cached_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (latitude, longitude, provider)
);

CREATE TABLE route_cache (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    origin_latitude NUMERIC(9, 6) NOT NULL,
    origin_longitude NUMERIC(9, 6) NOT NULL,
    destination_latitude NUMERIC(9, 6) NOT NULL,
    destination_longitude NUMERIC(9, 6) NOT NULL,
    distance_meters INTEGER,
    duration_seconds INTEGER,
    provider VARCHAR(40) NOT NULL,
    cached_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
