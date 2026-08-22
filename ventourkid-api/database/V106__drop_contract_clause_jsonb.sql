-- Bỏ điều khoản JSONB: mẫu Manager chỉ lưu HTML `content`; hợp đồng snapshot HTML + variables.
ALTER TABLE public.contract_templates DROP COLUMN IF EXISTS clauses;
ALTER TABLE public.contracts DROP COLUMN IF EXISTS clauses;
