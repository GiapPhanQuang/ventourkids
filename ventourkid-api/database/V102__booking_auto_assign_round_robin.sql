-- V102 — Booking Auto-Assign (Round-Robin Load-Balancing)
-- ADR-ALT-ASSIGN: khi Trường tạo booking ONLINE, hệ thống tự động phân công cho Sale
-- đang có ít booking đang xử lý nhất. Sale có thể từ chối (decline); hệ thống ghi nhận
-- vào declined_by_sales_ids và tự động gán sang Sale tiếp theo.
--
-- Áp dụng theo thứ tự:
--   1. ALTER TABLE bookings — thêm declined_by_sales_ids
--   2. ALTER TABLE bookings — thêm created_by_sales_profile_id (lưu gốc, không đổi)
--   3. ALTER TABLE user_profiles — thêm last_assigned_at (tiebreaker round-robin)
--   4. Tạo bảng booking_transfer_histories (lưu vết chuyển giao)
--   5. Indexes

-- 1. Cột declined_by_sales_ids: mảng UUID (jsonb) ghi lại các Sale đã từ chối booking này.
--    Thuật toán Auto-Assign sẽ loại trừ những người này khi tìm người tiếp theo.
ALTER TABLE public.bookings
    ADD COLUMN IF NOT EXISTS declined_by_sales_ids jsonb DEFAULT '[]'::jsonb NOT NULL;

COMMENT ON COLUMN public.bookings.declined_by_sales_ids
    IS 'Array of sales_staff_profile UUIDs that have declined this booking. Auto-assign skips these.';

-- 2. Cột created_by_sales_profile_id: lưu Sale tạo booking OFFLINE gốc ban đầu.
--    Trường này cố định sau khi tạo — không bao giờ bị thay đổi khi chuyển giao.
ALTER TABLE public.bookings
    ADD COLUMN IF NOT EXISTS created_by_sales_profile_id uuid;

COMMENT ON COLUMN public.bookings.created_by_sales_profile_id
    IS 'ID of Sales Staff who originally created an OFFLINE booking. Immutable after creation.';

-- Backfill: booking OFFLINE cũ — người tạo = người đang phụ trách hiện tại
UPDATE public.bookings
SET created_by_sales_profile_id = sales_staff_profile_id
WHERE channel = 'OFFLINE'
  AND created_by_sales_profile_id IS NULL
  AND sales_staff_profile_id IS NOT NULL;

-- 3. Cột last_assigned_at trên user_profiles (tiebreaker khi 2 Sale đang có cùng số booking).
--    Sale nào lâu nhất chưa được gán sẽ được ưu tiên hơn trong trường hợp bằng nhau.
ALTER TABLE public.user_profiles
    ADD COLUMN IF NOT EXISTS last_assigned_at timestamp with time zone;

COMMENT ON COLUMN public.user_profiles.last_assigned_at
    IS 'Timestamp when this Sales Staff was last assigned a booking. Used as tiebreaker in round-robin.';

-- 4. Bảng booking_transfer_histories — lưu vết mỗi lần gán/chuyển giao booking.
CREATE TABLE IF NOT EXISTS public.booking_transfer_histories (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    booking_id uuid NOT NULL,
    from_sales_profile_id uuid,          -- NULL khi lần gán đầu tiên (chưa ai nhận)
    to_sales_profile_id uuid,            -- NULL khi auto-assign thất bại (hết Sale)
    assignment_type character varying(30) NOT NULL, -- AUTO_ASSIGN | SALE_DECLINE | MANAGER_REASSIGN
    triggered_by_account_id uuid,        -- NULL khi do System tự gán
    reason character varying(1000),
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT pk_booking_transfer_histories PRIMARY KEY (id),
    CONSTRAINT chk_transfer_assignment_type CHECK (
        assignment_type = ANY (ARRAY['AUTO_ASSIGN'::text, 'SALE_DECLINE'::text, 'MANAGER_REASSIGN'::text])
    )
);

COMMENT ON TABLE public.booking_transfer_histories
    IS 'Audit trail for every booking assignment change (auto-assign, sale decline, manager override).';

-- 5. Indexes
CREATE INDEX IF NOT EXISTS idx_booking_transfer_histories_booking_id
    ON public.booking_transfer_histories (booking_id);

CREATE INDEX IF NOT EXISTS idx_bookings_sales_staff_profile_id
    ON public.bookings (sales_staff_profile_id)
    WHERE sales_staff_profile_id IS NOT NULL;
