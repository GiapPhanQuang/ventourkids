-- Required by SchoolRepository.findTop20ByNameUnaccent (school dedupe on registration).
-- Run once in Supabase SQL Editor (or enable "unaccent" under Database → Extensions).
CREATE EXTENSION IF NOT EXISTS unaccent;
