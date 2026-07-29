-- A checkpoint represents one scheduled instant.  Runtime plan items retain their own time ranges.
ALTER TABLE operation_checkpoints
    DROP COLUMN IF EXISTS planned_end;
