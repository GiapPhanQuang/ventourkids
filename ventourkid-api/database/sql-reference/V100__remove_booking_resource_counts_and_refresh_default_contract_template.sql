-- Run once against the production PostgreSQL database after a verified backup.
-- This project uses manual schema rollout; this file is a reviewable deployment script.
BEGIN;

-- Resources are assigned in the operation plan, not estimated on a booking proposal.
ALTER TABLE IF EXISTS public.booking_versions
    DROP COLUMN IF EXISTS number_of_tour_guides,
    DROP COLUMN IF EXISTS number_of_trackers,
    DROP COLUMN IF EXISTS number_of_vehicles,
    DROP COLUMN IF EXISTS vehicle_type;

ALTER TABLE IF EXISTS public.bookings
    DROP COLUMN IF EXISTS expected_tour_guide_count;

-- Refresh only the legacy built-in clause template (content IS NULL), preserving any
-- Tour Manager-authored rich HTML template unchanged.
WITH patched AS (
    SELECT ct.id,
           jsonb_agg(
               CASE
                   WHEN item.clause->>'heading' = 'NỘI DUNG CHUYẾN THAM QUAN' THEN
                       jsonb_set(item.clause, '{body}', to_jsonb(E'- Khối lớp tham gia: {{khoi_lop}}\n- Số học sinh dự kiến: {{so_hoc_sinh}}\n- Số giáo viên đi cùng: {{so_giao_vien}}\n- Số phụ huynh đi cùng: {{so_phu_huynh}}\n- Ngày dự kiến: {{ngay_tham_quan}}\n- Hoạt động trong chuyến đi: {{danh_sach_hoat_dong}}'::text))
                   WHEN item.clause->>'heading' = 'TRÁCH NHIỆM CỦA BÊN B' THEN
                       jsonb_set(item.clause, '{body}', to_jsonb(E'- Tổ chức chuyến tham quan an toàn, đúng lịch trình đã thống nhất tại Điều 1.\n- Bố trí nhân sự và phương tiện phù hợp để tổ chức chuyến đi an toàn.\n- Mua bảo hiểm cho học sinh trong suốt hành trình.'::text))
                   ELSE item.clause
               END
               ORDER BY item.ordinality
           ) AS clauses
    FROM public.contract_templates ct
    CROSS JOIN LATERAL jsonb_array_elements(ct.clauses) WITH ORDINALITY AS item(clause, ordinality)
    WHERE ct.content IS NULL
      AND ct.name = 'Hợp đồng dịch vụ tổ chức chuyến tham quan — Mặc định'
    GROUP BY ct.id
)
UPDATE public.contract_templates ct
SET clauses = patched.clauses,
    updated_at = NOW()
FROM patched
WHERE ct.id = patched.id;

COMMIT;
