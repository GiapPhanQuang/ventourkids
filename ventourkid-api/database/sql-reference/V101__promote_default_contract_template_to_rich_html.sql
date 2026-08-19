-- Run once after V100. It upgrades only the legacy built-in ACTIVE template.
BEGIN;

UPDATE public.contract_templates
SET content = E'<h1>HỢP ĐỒNG DỊCH VỤ TỔ CHỨC CHUYẾN THAM QUAN</h1>\n<p style="text-align:center"><em>Số: ……/HĐDV-VTK</em></p>\n<p>Hôm nay, ngày …… tháng …… năm ……, hai bên gồm:</p>\n<table><tbody><tr><td><strong>BÊN A — NHÀ TRƯỜNG</strong><br>Đơn vị: {{ten_truong}}<br>Đại diện: {{nguoi_lien_he}}</td><td><strong>BÊN B — VENTOURKIDS</strong><br>Đại diện: {{dai_dien_b}}<br>Điện thoại: {{dien_thoai_b}}</td></tr></tbody></table>\n<h2>ĐIỀU 1. NỘI DUNG CHUYẾN ĐI</h2><p>Khối lớp: {{khoi_lop}}; số học sinh: {{so_hoc_sinh}}; giáo viên đi cùng: {{so_giao_vien}}; phụ huynh đi cùng: {{so_phu_huynh}}; ngày tham quan: {{ngay_tham_quan}}.</p><p>Hoạt động: {{danh_sach_hoat_dong}}</p>\n<h2>ĐIỀU 2. GIÁ TRỊ VÀ THANH TOÁN</h2><p>Đơn giá: {{don_gia}}. Tổng giá trị dự kiến: {{tong_gia_tri}}. Đặt cọc: {{tien_coc}}.</p>\n<h2>ĐIỀU 3. HIỆU LỰC</h2><p>Hợp đồng được lập thành 02 bản có giá trị pháp lý như nhau, mỗi bên giữ 01 bản.</p>\n<table><tbody><tr><td style="text-align:center"><strong>ĐẠI DIỆN BÊN A</strong><br><em>(Ký, ghi rõ họ tên)</em></td><td style="text-align:center"><strong>ĐẠI DIỆN BÊN B</strong><br><em>(Ký, ghi rõ họ tên)</em></td></tr></tbody></table>'::text,
    updated_at = NOW()
WHERE name = 'Hợp đồng dịch vụ tổ chức chuyến tham quan — Mặc định'
  AND status = 'ACTIVE'
  AND content IS NULL;

COMMIT;
