-- Required by school + destination dedupe name search (findTop20ByNameUnaccent,
-- DestinationRepository.findByNormalizedNameLike). Without this extension those
-- queries fail at runtime (duplicate preflight may 500).
-- Run once in Supabase SQL Editor (or enable "unaccent" under Database → Extensions).
CREATE EXTENSION IF NOT EXISTS unaccent;
