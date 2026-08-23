-- Remove VietOCR assist columns. Confirmed contract amounts remain the source of truth.
ALTER TABLE contracts
    DROP COLUMN IF EXISTS ocr_total_amount,
    DROP COLUMN IF EXISTS ocr_deposit_amount,
    DROP COLUMN IF EXISTS ocr_currency,
    DROP COLUMN IF EXISTS ocr_confidence,
    DROP COLUMN IF EXISTS ocr_raw_json,
    DROP COLUMN IF EXISTS ocr_extracted_at;
