-- G17 meal-allergy confirmation on MEAL checkpoints.
-- Chạy tay trên DB rồi RESTART BE (ddl-auto:none).

ALTER TABLE public.operation_checkpoints
    ADD COLUMN IF NOT EXISTS meal_allergy_confirmed_at timestamp with time zone,
    ADD COLUMN IF NOT EXISTS meal_allergy_confirmed_by uuid;

COMMENT ON COLUMN public.operation_checkpoints.meal_allergy_confirmed_at IS
    'G17: when operator confirmed food-allergy check for this MEAL stop';
COMMENT ON COLUMN public.operation_checkpoints.meal_allergy_confirmed_by IS
    'Account id of the actor who confirmed G17 for this MEAL stop';
