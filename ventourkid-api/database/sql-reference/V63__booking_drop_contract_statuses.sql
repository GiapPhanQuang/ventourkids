-- Cleanup: booking CONTRACT_* statuses are dead — contract lifecycle lives on contracts table.
-- Remap any leftover bookings so they can finalize ACCEPTED → CONFIRMED.
-- Apply manually when ddl-auto: none.

UPDATE public.bookings
SET status = 'ACCEPTED',
    updated_at = now()
WHERE status IN ('CONTRACT_UPLOADED', 'CONTRACT_APPROVED');

COMMENT ON COLUMN public.bookings.status IS
    'Booking lifecycle. Contract review/signing uses contracts.status; booking goes ACCEPTED → CONFIRMED on finalize.';
