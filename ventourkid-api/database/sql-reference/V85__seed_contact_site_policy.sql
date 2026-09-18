-- Seed public contact site config into system_policies (no new table).
-- Safe to re-run (ON CONFLICT DO NOTHING).

INSERT INTO system_policies (
    id, category, code, name, description, value_text, value_jsonb, created_at, updated_at
)
VALUES (
    '40000000-0000-4000-8000-000000000010',
    'PUBLIC_SITE',
    'CONTACT_SITE',
    'Public Contact Site Config',
    'Public contact display fields for /contact and landing footer',
    'hello@ventourkids.vn',
    '{
      "email": "hello@ventourkids.vn",
      "phone": "",
      "address": "Hà Nội, Việt Nam",
      "workingHours": "T2–T6, 08:00–17:30",
      "supportEmail": "support@ventourkids.vn",
      "privacyEmail": "privacy@ventourkids.vn",
      "introText": "Liên hệ đội ngũ VentourKids để tư vấn tour trải nghiệm cho nhà trường.",
      "formEnabled": true
    }'::jsonb,
    NOW(),
    NOW()
)
ON CONFLICT (code) DO NOTHING;
