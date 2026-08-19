package com.ventourkids.features.booking.service;

import com.ventourkids.features.booking.entity.ContractTemplate;
import com.ventourkids.features.booking.entity.ContractTemplateClause;
import com.ventourkids.features.booking.entity.ContractTemplateStatus;
import com.ventourkids.features.booking.repository.ContractTemplateRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Seed template hợp đồng mặc định v1 (ADR-ALT-03) — thay cho nội dung hardcode trong
 * generateContentFromBooking() cũ. Chạy lúc khởi động, idempotent (chỉ seed khi chưa có
 * template ACTIVE nào). Clauses lưu trong JSONB, không còn bảng riêng.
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
            <h2>ĐIỀU 2. GIÁ TRỊ VÀ THANH TOÁN</h2><p>Đơn giá: {{don_gia}}. Tổng giá trị dự kiến: {{tong_gia_tri}}. Đặt cọc: {{tien_coc}}.</p>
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

        int order = 0;
        addClause(template, order++, "NỘI DUNG CHUYẾN THAM QUAN", """
                - Khối lớp tham gia: {{khoi_lop}}
                - Số học sinh dự kiến: {{so_hoc_sinh}}
                - Số giáo viên đi cùng: {{so_giao_vien}}
                - Số phụ huynh đi cùng: {{so_phu_huynh}}
                - Ngày dự kiến: {{ngay_tham_quan}}
                - Hoạt động trong chuyến đi: {{danh_sach_hoat_dong}}""", false, true);
        addClause(template, order++, "GIÁ TRỊ HỢP ĐỒNG VÀ PHƯƠNG THỨC THANH TOÁN", """
                - Đơn giá: {{don_gia}} VNĐ/học sinh.
                - Tổng giá trị hợp đồng (dự kiến): {{tong_gia_tri}} VNĐ.
                - Đặt cọc: {{phan_tram_coc}}% tổng giá trị = {{tien_coc}} VNĐ, thanh toán khi ký hợp đồng.
                - Phần còn lại thanh toán trước ngày khởi hành theo thỏa thuận bằng văn bản giữa hai bên.""", false, true);
        addClause(template, order++, "TRÁCH NHIỆM CỦA BÊN B", """
                - Tổ chức chuyến tham quan an toàn, đúng lịch trình đã thống nhất tại Điều 1.
                - Bố trí nhân sự và phương tiện phù hợp để tổ chức chuyến đi an toàn.
                - Mua bảo hiểm cho học sinh trong suốt hành trình.""", false, true);
        addClause(template, order++, "TRÁCH NHIỆM CỦA BÊN A", """
                - Cung cấp danh sách học sinh và thông tin cần thiết đúng thời hạn.
                - Thanh toán đầy đủ, đúng hạn theo Điều 2.
                - Phối hợp quản lý học sinh trong suốt chuyến đi.""", false, true);
        addClause(template, order++, "ĐIỀU KHOẢN KHÁC", "{{thong_tin_khac}}", true, true);
        addClause(template, order, "HIỆU LỰC HỢP ĐỒNG", """
                Hợp đồng có hiệu lực kể từ ngày ký, được lập thành 02 bản có giá trị pháp lý như nhau,
                mỗi bên giữ 01 bản.""", false, true);

        templateRepository.save(template);
    }

    private void addClause(ContractTemplate template, int sortOrder, String heading, String body,
            boolean editable, boolean required) {
        ContractTemplateClause clause = new ContractTemplateClause();
        clause.setId(UUID.randomUUID());
        clause.setSortOrder(sortOrder);
        clause.setHeading(heading);
        clause.setBody(body);
        clause.setEditable(editable);
        clause.setRequired(required);
        template.getClauses().add(clause);
    }
}
