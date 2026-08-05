-- Contract commercial amounts + local VietOCR assist + revenue recognition (signed contract).
-- OCR runs in internal vietocr-service (Python); PDF/images never leave the deployment network.
-- Sales confirmation is the source of truth; OCR fields are suggestions only.
-- Apply manually (ddl-auto: none).

ALTER TABLE contracts
    ADD COLUMN IF NOT EXISTS ocr_total_amount numeric(14, 2),
    ADD COLUMN IF NOT EXISTS ocr_deposit_amount numeric(14, 2),
    ADD COLUMN IF NOT EXISTS ocr_currency varchar(8),
    ADD COLUMN IF NOT EXISTS ocr_confidence numeric(5, 4),
    ADD COLUMN IF NOT EXISTS ocr_raw_json jsonb,
    ADD COLUMN IF NOT EXISTS ocr_extracted_at timestamptz,
    ADD COLUMN IF NOT EXISTS confirmed_total_amount numeric(14, 2),
    ADD COLUMN IF NOT EXISTS confirmed_deposit_amount numeric(14, 2),
    ADD COLUMN IF NOT EXISTS confirmed_currency varchar(8),
    ADD COLUMN IF NOT EXISTS amounts_confirmed_at timestamptz,
    ADD COLUMN IF NOT EXISTS amounts_confirmed_by uuid,
    ADD COLUMN IF NOT EXISTS revenue_recognized_at timestamptz;

COMMENT ON COLUMN contracts.ocr_total_amount IS
    'VietOCR-suggested contract total from signed PDF (local service; not authoritative)';

COMMENT ON COLUMN contracts.ocr_deposit_amount IS
    'VietOCR-suggested deposit from signed PDF (local service; not authoritative)';

COMMENT ON COLUMN contracts.ocr_currency IS
    'Currency parsed by VietOCR amount parser (default VND)';

COMMENT ON COLUMN contracts.ocr_confidence IS
    '0–1 confidence from VietOCR + amount parser (keyword match, digit clarity)';

COMMENT ON COLUMN contracts.ocr_raw_json IS
    'VietOCR audit payload: { engine, mode, rawText, pageCount, proposalHints, parseNotes } — no image bytes';

COMMENT ON COLUMN contracts.ocr_extracted_at IS
    'When ventourkid-api last called internal vietocr-service for this contract';

COMMENT ON COLUMN contracts.confirmed_total_amount IS
    'Sales-confirmed contract total — source of truth for revenue (may differ from proposal/OCR)';

COMMENT ON COLUMN contracts.confirmed_deposit_amount IS
    'Sales-confirmed deposit amount';

COMMENT ON COLUMN contracts.confirmed_currency IS
    'Sales-confirmed currency (default VND)';

COMMENT ON COLUMN contracts.amounts_confirmed_at IS
    'When Sales confirmed amounts before finalize';

COMMENT ON COLUMN contracts.amounts_confirmed_by IS
    'Account that confirmed contract amounts (Sales)';

COMMENT ON COLUMN contracts.revenue_recognized_at IS
    'Set on finalize when booking is CONFIRMED; recognized revenue = confirmed_total_amount';
