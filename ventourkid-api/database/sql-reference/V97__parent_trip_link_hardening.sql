-- Parent trip-link hardening (OTP-only parent linking).
-- Safe to re-run (IF NOT EXISTS / guarded updates).

-- 1) Backfill expires_at for ACTIVE TRIP links that never expire
UPDATE parent_links pl
SET expires_at = COALESCE(
        (
            SELECT (b.desired_tour_date + INTERVAL '7 day')::timestamp AT TIME ZONE 'UTC'
            FROM operation_plans op
            JOIN bookings b ON b.id = op.booking_id
            WHERE op.id = pl.operation_plan_id
              AND b.desired_tour_date IS NOT NULL
            LIMIT 1
        ),
        COALESCE(pl.linked_at, pl.created_at, now()) + INTERVAL '7 day'
    ),
    updated_at = now()
WHERE pl.link_type = 'TRIP'
  AND pl.status = 'ACTIVE'
  AND pl.expires_at IS NULL;

-- 2) Dedupe ACTIVE TRIP rows: keep newest per (parent, plan, roster)
WITH ranked AS (
    SELECT id,
           ROW_NUMBER() OVER (
               PARTITION BY parent_profile_id, operation_plan_id, roster_student_id
               ORDER BY updated_at DESC NULLS LAST, linked_at DESC NULLS LAST, created_at DESC NULLS LAST
           ) AS rn
    FROM parent_links
    WHERE link_type = 'TRIP'
      AND status = 'ACTIVE'
      AND parent_profile_id IS NOT NULL
      AND operation_plan_id IS NOT NULL
      AND roster_student_id IS NOT NULL
)
UPDATE parent_links pl
SET status = 'REVOKED',
    revoked_at = COALESCE(pl.revoked_at, now()),
    updated_at = now()
FROM ranked r
WHERE pl.id = r.id
  AND r.rn > 1;

-- 3) One ACTIVE TRIP link per parent + plan + roster student
CREATE UNIQUE INDEX IF NOT EXISTS uk_parent_links_active_trip
    ON parent_links (parent_profile_id, operation_plan_id, roster_student_id)
    WHERE link_type = 'TRIP'
      AND status = 'ACTIVE'
      AND parent_profile_id IS NOT NULL
      AND operation_plan_id IS NOT NULL
      AND roster_student_id IS NOT NULL;
