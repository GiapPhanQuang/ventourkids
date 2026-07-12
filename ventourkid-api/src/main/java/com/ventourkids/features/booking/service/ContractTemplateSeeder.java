package com.ventourkids.features.booking.service;

import com.ventourkids.features.booking.entity.ContractTemplate;
import com.ventourkids.features.booking.entity.ContractTemplateClause;
import com.ventourkids.features.booking.entity.ContractTemplateStatus;
import com.ventourkids.features.booking.repository.ContractTemplateClauseRepository;
import com.ventourkids.features.booking.repository.ContractTemplateRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seed template hợp đồng mặc định v1 (ADR-ALT-03) — thay cho nội dung hardcode trong
 * generateContentFromBooking() cũ. Chạy lúc khởi động, idempotent (chỉ seed khi chưa có
 * template ACTIVE nào). Dự án không dùng Flyway nên seed bằng runner thay vì SQL tay.
 */
@Component
public class ContractTemplateSeeder implements ApplicationRunner {

    static final String DEFAULT_TEMPLATE_NAME = "Hợp đồng dịch vụ tổ chức chuyến tham quan — Mặc định";

    private final ContractTemplateRepository templateRepository;
    private final ContractTemplateClauseRepository clauseRepository;

    public ContractTemplateSeeder(ContractTemplateRepository templateRepository,
            ContractTemplateClauseRepository clauseRepository) {
        this.templateRepository = templateRepository;
        this.clauseRepository = clauseRepository;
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
        template.setContent(null);
        template = templateRepository.save(template);

        int order = 0;
        seedClause(template, order++, "NỘI DUNG CHUYẾN THAM QUAN", """
                - Khối lớp tham gia: {{khoi_lop}}
                - Số học sinh dự kiến: {{so_hoc_sinh}}
                - Số hướng dẫn viên: {{so_hdv}}
                - Số thiết bị theo dõi (tracker): {{so_tracker}}
                - Phương tiện: {{so_xe}} xe ({{loai_xe}})
                - Ngày dự kiến: {{ngay_tham_quan}}
                - Hoạt động trong chuyến đi: {{danh_sach_hoat_dong}}""", false, true);
        seedClause(template, order++, "GIÁ TRỊ HỢP ĐỒNG VÀ PHƯƠNG THỨC THANH TOÁN", """
                - Đơn giá: {{don_gia}} VNĐ/học sinh.
                - Tổng giá trị hợp đồng (dự kiến): {{tong_gia_tri}} VNĐ.
                - Đặt cọc: {{phan_tram_coc}}% tổng giá trị = {{tien_coc}} VNĐ, thanh toán khi ký hợp đồng.
                - Phần còn lại thanh toán trước ngày khởi hành theo thỏa thuận bằng văn bản giữa hai bên.""", false, true);
        seedClause(template, order++, "TRÁCH NHIỆM CỦA BÊN B", """
                - Tổ chức chuyến tham quan an toàn, đúng lịch trình đã thống nhất tại Điều 1.
                - Bố trí đầy đủ hướng dẫn viên, phương tiện và thiết bị theo dõi như cam kết.
                - Mua bảo hiểm cho học sinh trong suốt hành trình.""", false, true);
        seedClause(template, order++, "TRÁCH NHIỆM CỦA BÊN A", """
                - Cung cấp danh sách học sinh và thông tin cần thiết đúng thời hạn.
                - Thanh toán đầy đủ, đúng hạn theo Điều 2.
                - Phối hợp quản lý học sinh trong suốt chuyến đi.""", false, true);
        seedClause(template, order++, "ĐIỀU KHOẢN KHÁC", "{{thong_tin_khac}}", true, true);
        seedClause(template, order, "HIỆU LỰC HỢP ĐỒNG", """
                Hợp đồng có hiệu lực kể từ ngày ký, được lập thành 02 bản có giá trị pháp lý như nhau,
                mỗi bên giữ 01 bản.""", false, true);
    }

    private void seedClause(ContractTemplate template, int sortOrder, String heading, String body,
            boolean editable, boolean required) {
        ContractTemplateClause clause = new ContractTemplateClause();
        clause.setTemplate(template);
        clause.setSortOrder(sortOrder);
        clause.setHeading(heading);
        clause.setBody(body);
        clause.setEditable(editable);
        clause.setRequired(required);
        clauseRepository.save(clause);
    }
}
