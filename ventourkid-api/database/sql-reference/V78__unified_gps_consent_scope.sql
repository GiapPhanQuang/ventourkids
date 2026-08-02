-- One GPS consent covers both vehicle location and individual GPS devices.
-- Keep only the most recent active legacy GPS decision per student as active.
WITH ranked_active_gps AS (
    SELECT id,
           row_number() OVER (
               PARTITION BY operation_plan_id, roster_student_id
               ORDER BY confirmed_at DESC, created_at DESC, id DESC
           ) AS position
    FROM public.authorization_records
    WHERE scope IN ('INDIVIDUAL_TRACKER', 'VEHICLE_GPS_TRACKING')
      AND superseded_at IS NULL
)
UPDATE public.authorization_records record
SET superseded_at = NOW()
FROM ranked_active_gps ranked
WHERE record.id = ranked.id
  AND ranked.position > 1;

ALTER TABLE public.authorization_records
    DROP CONSTRAINT IF EXISTS authorization_records_scope_chk;

UPDATE public.authorization_records
SET scope = 'GPS_TRACKING'
WHERE scope IN ('INDIVIDUAL_TRACKER', 'VEHICLE_GPS_TRACKING');

ALTER TABLE public.authorization_records
    ADD CONSTRAINT authorization_records_scope_chk CHECK (scope IN (
        'FACE_ATTENDANCE', 'GPS_TRACKING', 'MEDIA_VISIBILITY', 'LIVESTREAM_ACCESS'
    ));

-- Normalize plan packages that have already been created but not yet sent again.
UPDATE public.operation_plans
SET parent_consent_package = jsonb_set(
        parent_consent_package,
        '{scopeDescriptions}',
        (COALESCE(parent_consent_package->'scopeDescriptions', '{}'::jsonb)
            - 'INDIVIDUAL_TRACKER' - 'VEHICLE_GPS_TRACKING')
        || jsonb_build_object(
            'GPS_TRACKING',
            COALESCE(
                parent_consent_package->'scopeDescriptions'->'GPS_TRACKING',
                parent_consent_package->'scopeDescriptions'->'VEHICLE_GPS_TRACKING',
                parent_consent_package->'scopeDescriptions'->'INDIVIDUAL_TRACKER',
                to_jsonb('Theo dõi vị trí xe và thiết bị GPS cá nhân trong thời gian diễn ra chuyến đi.'::text)
            )
        ),
        true
    )
WHERE parent_consent_package ? 'scopeDescriptions';

-- Normalize snapshots in links that parents may still open from an existing email/SMS.
UPDATE public.parent_links
SET attrs = jsonb_set(
        attrs,
        '{consentPackageSnapshot,scopeDescriptions}',
        (COALESCE(attrs->'consentPackageSnapshot'->'scopeDescriptions', '{}'::jsonb)
            - 'INDIVIDUAL_TRACKER' - 'VEHICLE_GPS_TRACKING')
        || jsonb_build_object(
            'GPS_TRACKING',
            COALESCE(
                attrs->'consentPackageSnapshot'->'scopeDescriptions'->'GPS_TRACKING',
                attrs->'consentPackageSnapshot'->'scopeDescriptions'->'VEHICLE_GPS_TRACKING',
                attrs->'consentPackageSnapshot'->'scopeDescriptions'->'INDIVIDUAL_TRACKER',
                to_jsonb('Theo dõi vị trí xe và thiết bị GPS cá nhân trong thời gian diễn ra chuyến đi.'::text)
            )
        ),
        true
    )
WHERE attrs->'consentPackageSnapshot' ? 'scopeDescriptions';
