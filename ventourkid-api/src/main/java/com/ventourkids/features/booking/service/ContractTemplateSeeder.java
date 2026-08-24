package com.ventourkids.features.booking.service;

import com.ventourkids.features.booking.entity.ContractTemplate;
import com.ventourkids.features.booking.entity.ContractTemplateStatus;
import com.ventourkids.features.booking.repository.ContractTemplateRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seed template hợp đồng mặc định (HTML). Idempotent — chỉ chạy khi chưa có template ACTIVE.
 */
@Component
public class ContractTemplateSeeder implements ApplicationRunner {

    static final String DEFAULT_TEMPLATE_NAME = "Hợp đồng dịch vụ tổ chức chuyến tham quan — Mặc định";
    static final String DEFAULT_RICH_CONTENT = """
            <h1>HỢP ĐỒNG DỊCH VỤ TỔ CHỨC CHUYẾN THAM QUAN</h1>
            <p style="text-align:center"><em>Số: ……/HĐDV-VTK</em></p>
            <p>Hôm nay, ngày …… tháng …… năm ……, hai bên gồm:</p>
            <table><tbody><tr><td><strong>BÊN A — NHÀ TRƯỜNG</strong><br>Đơn vị: {{ten_truong}}<br>Đại diện: {{nguoi_lien_he}}</td><td><strong>BÊN B — VENTOURKIDS</strong><br>Đại diện: {{dai_dien_b}}<br>Điện thoại: {{dien_thoai_b}}</td></tr></tbody></table>
            <h2>ĐIỀU 1. NỘI DUNG CHUYẾN ĐI</h2><p>Khối lớp: {{khoi_lop}}; số học sinh: {{so_hoc_sinh}}; giáo viên đi cùng: {{so_giao_vien}}; phụ huynh đi cùng: {{so_phu_huynh}}; ngày tham quan: {{ngay_tham_quan}}.</p><p>Hoạt động: {{danh_sach_hoat_dong}}</p>
            <h2>ĐIỀU 2. GIÁ TRỊ VÀ THANH TOÁN</h2>
            <p>Đơn giá học sinh: {{don_gia}}.</p>
            <p>Đơn giá giáo viên: {{don_gia_gv}} (0 = miễn phí).</p>
            <p>Đơn giá phụ huynh: {{don_gia_ph}} (0 = miễn phí).</p>
            <p>Thành tiền học sinh: {{so_hoc_sinh}} × {{don_gia}} = {{thanh_tien_hs}}.</p>
            <p>Thành tiền giáo viên: {{so_giao_vien}} × {{don_gia_gv}} = {{thanh_tien_gv}}.</p>
            <p>Thành tiền phụ huynh: {{so_phu_huynh}} × {{don_gia_ph}} = {{thanh_tien_ph}}.</p>
            <p>Tổng giá trị dự kiến: {{tong_gia_tri}}. Đặt cọc: {{tien_coc}}.</p>
            <h2>ĐIỀU 3. HIỆU LỰC</h2><p>Hợp đồng được lập thành 02 bản có giá trị pháp lý như nhau, mỗi bên giữ 01 bản.</p>
            <table><tbody><tr><td style="text-align:center"><strong>ĐẠI DIỆN BÊN A</strong><br><em>(Ký, ghi rõ họ tên)</em></td><td style="text-align:center"><strong>ĐẠI DIỆN BÊN B</strong><br><em>(Ký, ghi rõ họ tên)</em></td></tr></tbody></table>
            """;

    private final ContractTemplateRepository templateRepository;

    public ContractTemplateSeeder(ContractTemplateRepository templateRepository) {
        this.templateRepository = templateRepository;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (templateRepository.countByStatus(ContractTemplateStatus.ACTIVE) > 0) {
            return;
        }

        ContractTemplate template = new ContractTemplate();
        template.setName(DEFAULT_TEMPLATE_NAME);
        template.setVersion(1);
        template.setStatus(ContractTemplateStatus.ACTIVE);
        template.setContent(DEFAULT_RICH_CONTENT);
        templateRepository.save(template);
    }
}
