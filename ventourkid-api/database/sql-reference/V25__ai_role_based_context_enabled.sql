UPDATE system_policy
SET value_text = 'true',
    updated_at = CURRENT_TIMESTAMP
WHERE code = 'AI_ROLE_BASED_CONTEXT';
