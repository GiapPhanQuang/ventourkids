-- Template ACTIVE: thay cả khối Điều 2 (không phụ thuộc HTML TinyMCE khớp từng ký tự).
UPDATE public.contract_templates
SET content = regexp_replace(
        content,
        '<h2[^>]*>ĐIỀU 2[^<]*</h2>(?:(?!<h2)[\s\S])*',
        '<h2>ĐIỀU 2. GIÁ TRỊ VÀ THANH TOÁN</h2><p>Học sinh: {{so_hoc_sinh}} × {{don_gia}} = {{thanh_tien_hs}}.</p><p>Giáo viên: {{so_giao_vien}} × {{don_gia_gv}} = {{thanh_tien_gv}} (0 = miễn phí).</p><p>Phụ huynh: {{so_phu_huynh}} × {{don_gia_ph}} = {{thanh_tien_ph}} (0 = miễn phí).</p><p>Tổng giá trị dự kiến: {{tong_gia_tri}}. Đặt cọc: {{tien_coc}}.</p>',
        'g'
    ),
    updated_at = now()
WHERE status = 'ACTIVE'
  AND content IS NOT NULL
  AND content ~* 'ĐIỀU 2';

UPDATE public.contract_templates
SET content = regexp_replace(
        content,
        '<p>[^<]*Đơn giá[^<]*\{\{don_gia\}\}[^<]*</p>',
        '<p>Học sinh: {{so_hoc_sinh}} × {{don_gia}} = {{thanh_tien_hs}}.</p><p>Giáo viên: {{so_giao_vien}} × {{don_gia_gv}} = {{thanh_tien_gv}} (0 = miễn phí).</p><p>Phụ huynh: {{so_phu_huynh}} × {{don_gia_ph}} = {{thanh_tien_ph}} (0 = miễn phí).</p><p>Tổng giá trị dự kiến: {{tong_gia_tri}}. Đặt cọc: {{tien_coc}}.</p>',
        'g'
    ),
    updated_at = now()
WHERE status = 'ACTIVE'
  AND content IS NOT NULL
  AND content LIKE '%Đơn giá%'
  AND content LIKE '%{{don_gia}}%'
  AND content NOT LIKE '%{{thanh_tien_gv}}%';
