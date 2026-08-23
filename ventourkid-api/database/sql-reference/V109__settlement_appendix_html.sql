-- Snapshot HTML phụ lục pháp lý đóng băng lúc chốt quyết toán.
ALTER TABLE tour_settlements
    ADD COLUMN IF NOT EXISTS appendix_html text;
