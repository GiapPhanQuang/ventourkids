-- =============================================================================
-- V55: Parent Invitations & Field Grants (Parent SMS Invitation feature)
--
-- Adds:
--   1. accounts flags: must_change_password, invitation_activated_at
--   2. parent_invitations table (token hash, TTL, PENDING/ACCEPTED/EXPIRED/REVOKED)
--   3. trip_field_grants (Track B: TEACHER/ACCOMPANYING_PARENT scoped capabilities)
--   4. attendance_sessions.operation_vehicle_id + unique OPEN per vehicle+checkpoint
--
-- Note: không tạo bảng join parent_invitation_roster_students — học sinh/adult
-- đã invite suy ra từ parent_links / trip_field_grants + invitation_id.
-- =============================================================================

-- ----------------------------------------------------------------------------
-- 1. accounts — add invitation flags
-- ----------------------------------------------------------------------------
ALTER TABLE accounts
  ADD COLUMN IF NOT EXISTS must_change_password     boolean      NOT NULL DEFAULT false,
  ADD COLUMN IF NOT EXISTS invitation_activated_at  timestamptz  NULL;

COMMENT ON COLUMN accounts.must_change_password IS
  'True for provisioned parent/teacher accounts that must activate via invitation link before normal login';

COMMENT ON COLUMN accounts.invitation_activated_at IS
  'Timestamp when the account was first activated via invitation set-password flow';

-- ----------------------------------------------------------------------------
-- 2. parent_invitations — one per account+plan+invite_kind while PENDING
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS parent_invitations (
  id                    uuid         PRIMARY KEY,
  account_id            uuid         NOT NULL REFERENCES accounts(id),
  parent_profile_id     uuid         NOT NULL REFERENCES user_profiles(id),
  operation_plan_id     uuid         NOT NULL REFERENCES operation_plans(id),
  invite_kind           varchar(20)  NOT NULL DEFAULT 'GUARDIAN',   -- GUARDIAN | FIELD_ADULT
  token_hash            varchar(128) NOT NULL,
  status                varchar(32)  NOT NULL,
  expires_at            timestamptz  NOT NULL,
  used_at               timestamptz  NULL,
  revoked_at            timestamptz  NULL,
  invited_by_account_id uuid         NOT NULL REFERENCES accounts(id),
  last_sent_at          timestamptz  NOT NULL,
  send_count            int          NOT NULL DEFAULT 1,
  created_at            timestamptz  NOT NULL DEFAULT now(),
  updated_at            timestamptz  NOT NULL DEFAULT now(),
  CONSTRAINT parent_invitations_status_chk
    CHECK (status IN ('PENDING', 'ACCEPTED', 'EXPIRED', 'REVOKED')),
  CONSTRAINT parent_invitations_kind_chk
    CHECK (invite_kind IN ('GUARDIAN', 'FIELD_ADULT'))
);

-- Lookup by raw-token hash (for accept endpoint)
CREATE UNIQUE INDEX IF NOT EXISTS uq_parent_invitations_token_hash
  ON parent_invitations (token_hash);

-- At most one PENDING invitation per account+plan+kind
CREATE UNIQUE INDEX IF NOT EXISTS uq_parent_invitations_pending_account_plan_kind
  ON parent_invitations (account_id, operation_plan_id, invite_kind)
  WHERE status = 'PENDING';

CREATE INDEX IF NOT EXISTS idx_parent_invitations_plan
  ON parent_invitations (operation_plan_id, status);

CREATE INDEX IF NOT EXISTS idx_parent_invitations_account
  ON parent_invitations (account_id, status);

-- Drop legacy optional join table if a previous draft of V55 created it.
DROP TABLE IF EXISTS parent_invitation_roster_students;

-- ----------------------------------------------------------------------------
-- 3. trip_field_grants — Track B scoped capabilities (TEACHER / ACCOMPANYING_PARENT)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS trip_field_grants (
  id                   uuid         PRIMARY KEY,
  account_id           uuid         NOT NULL REFERENCES accounts(id),
  operation_plan_id    uuid         NOT NULL REFERENCES operation_plans(id),
  accompanying_id      uuid         NOT NULL REFERENCES booking_roster_accompanying(id),
  participant_role     varchar(40)  NOT NULL,              -- TEACHER | ACCOMPANYING_PARENT
  operation_vehicle_id uuid         NULL REFERENCES operation_vehicles(id),
  vehicle_scope        varchar(20)  NOT NULL,              -- ASSIGNED_VEHICLE | ALL_PLAN
  capabilities         jsonb        NOT NULL,              -- ["LIVESTREAM_VIEW","LIVESTREAM_PUBLISH","ATTENDANCE_OPERATE","MEDIA_UPLOAD"]
  status               varchar(20)  NOT NULL,              -- ACTIVE | EXPIRED | REVOKED
  starts_at            timestamptz  NOT NULL DEFAULT now(),
  expires_at           timestamptz  NOT NULL,
  invitation_id        uuid         NULL REFERENCES parent_invitations(id),
  created_at           timestamptz  NOT NULL DEFAULT now(),
  updated_at           timestamptz  NOT NULL DEFAULT now(),
  CONSTRAINT trip_field_grants_status_chk
    CHECK (status IN ('ACTIVE', 'EXPIRED', 'REVOKED')),
  CONSTRAINT trip_field_grants_scope_chk
    CHECK (vehicle_scope IN ('ASSIGNED_VEHICLE', 'ALL_PLAN'))
);

-- At most one ACTIVE grant per accompanying row
CREATE UNIQUE INDEX IF NOT EXISTS uq_trip_field_grants_active_accompanying
  ON trip_field_grants (accompanying_id)
  WHERE status = 'ACTIVE';

CREATE INDEX IF NOT EXISTS idx_trip_field_grants_account_plan
  ON trip_field_grants (account_id, operation_plan_id, status);

CREATE INDEX IF NOT EXISTS idx_trip_field_grants_expires
  ON trip_field_grants (expires_at)
  WHERE status = 'ACTIVE';

-- ----------------------------------------------------------------------------
-- 4. attendance_sessions — add vehicle column + unique OPEN per vehicle+checkpoint
-- ----------------------------------------------------------------------------
ALTER TABLE attendance_sessions
  ADD COLUMN IF NOT EXISTS operation_vehicle_id uuid NULL REFERENCES operation_vehicles(id);

COMMENT ON COLUMN attendance_sessions.operation_vehicle_id IS
  'Vehicle scope for this session; allows multiple operators to join the same OPEN session for the same vehicle+checkpoint';

-- Partial unique: at most one OPEN session per (tour, checkpoint, vehicle)
-- vehicle=NULL rows are exempt (legacy sessions without vehicle scope)
CREATE UNIQUE INDEX IF NOT EXISTS uq_attendance_open_per_vehicle_checkpoint
  ON attendance_sessions (tour_id, operation_checkpoint_id, operation_vehicle_id)
  WHERE status = 'OPEN' AND operation_vehicle_id IS NOT NULL;
