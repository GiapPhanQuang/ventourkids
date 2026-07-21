-- Normalize legacy FAQ audience token stored as plain text ALL.
UPDATE ai_knowledge_chunk
SET audience = '["guest","parent","school_representative"]'
WHERE upper(trim(audience)) = 'ALL';
