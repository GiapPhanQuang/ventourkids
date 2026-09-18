ALTER TABLE public.booking_versions
    ADD COLUMN IF NOT EXISTS price_per_teacher numeric(14, 2) NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS price_per_parent numeric(14, 2) NOT NULL DEFAULT 0;

COMMENT ON COLUMN public.booking_versions.price_per_teacher IS
    'Đơn giá / giáo viên trên đề xuất-hợp đồng. 0 = miễn phí (FOC).';
COMMENT ON COLUMN public.booking_versions.price_per_parent IS
    'Đơn giá / phụ huynh trên đề xuất-hợp đồng. 0 = miễn phí (FOC).';
