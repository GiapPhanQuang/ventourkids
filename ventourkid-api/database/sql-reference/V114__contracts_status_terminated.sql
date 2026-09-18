-- Allow ContractStatus.TERMINATED (late tour cancel). Also keep legacy SUBMITTED/APPROVED if present.
ALTER TABLE public.contracts DROP CONSTRAINT IF EXISTS ck_contracts_status;

ALTER TABLE public.contracts
    ADD CONSTRAINT ck_contracts_status CHECK (
        (status)::text = ANY (ARRAY[
            'DRAFT'::text,
            'PENDING_REVIEW'::text,
            'APPROVED_FOR_SIGNING'::text,
            'SIGNED'::text,
            'TERMINATED'::text,
            'REJECTED'::text,
            'SUBMITTED'::text,
            'APPROVED'::text
        ])
    );

COMMENT ON CONSTRAINT ck_contracts_status ON public.contracts IS
    'Contract lifecycle statuses including TERMINATED after late tour cancellation.';
