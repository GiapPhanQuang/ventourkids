-- V21 — Contract template versioned + clause-structured + vòng đời Contract mới (ADR-ALT-02/03).
-- THAM KHẢO/CHẠY TAY: ddl-auto tự tạo bảng contract_template_clauses và các cột mới;
-- phần (2) map dữ liệu status cũ BẮT BUỘC chạy tay nếu DB đã có contract từ vòng đời cũ.
-- Seed template mặc định KHÔNG cần SQL — ContractTemplateSeeder (ApplicationRunner) tự seed khi khởi động.

-- (1) Schema (ddl-auto tự tạo — liệt kê để đối chiếu):
ALTER TABLE contract_templates ADD COLUMN IF NOT EXISTS version INT NOT NULL DEFAULT 1;
ALTER TABLE contract_templates ADD COLUMN IF NOT EXISTS status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE';
ALTER TABLE contract_templates ADD COLUMN IF NOT EXISTS created_at TIMESTAMPTZ;
ALTER TABLE contract_templates ADD COLUMN IF NOT EXISTS updated_at TIMESTAMPTZ;
-- unique (name, version) do Hibernate tạo theo @UniqueConstraint

CREATE TABLE IF NOT EXISTS contract_template_clauses (
    id          UUID PRIMARY KEY,
    template_id UUID NOT NULL REFERENCES contract_templates (id),
    sort_order  INT NOT NULL,
    heading     VARCHAR(200) NOT NULL,
    body        TEXT NOT NULL,
    editable    BOOLEAN NOT NULL DEFAULT FALSE,
    required    BOOLEAN NOT NULL DEFAULT TRUE
);

ALTER TABLE contracts ADD COLUMN IF NOT EXISTS template_version INT;
ALTER TABLE contracts ADD COLUMN IF NOT EXISTS clauses JSONB;
ALTER TABLE contracts ADD COLUMN IF NOT EXISTS variables JSONB;

-- (2) ⚠️ CHẠY TAY nếu có contract cũ — ánh xạ vòng đời cũ (duyệt-sau-ký) sang mới (duyệt-trước-ký):
--     SUBMITTED (đã gửi duyệt bản scan) -> PENDING_REVIEW; APPROVED (đã duyệt, có bản ký) -> SIGNED.
UPDATE contracts SET status = 'PENDING_REVIEW' WHERE status = 'SUBMITTED';
UPDATE contracts SET status = 'SIGNED'         WHERE status = 'APPROVED';

-- (Rollback 1 chiều nếu revert code: đảo 2 UPDATE trên.)
