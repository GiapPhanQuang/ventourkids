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
 * Điều 12 khớp band hủy chuyến: ≥14 / 7–13 / 3–6 / &lt;3 ngày + lỗi Bên B / bất khả kháng.
 */
@Component
public class ContractTemplateSeeder implements ApplicationRunner {

    public static final String DEFAULT_TEMPLATE_NAME = "Hợp đồng dịch vụ tổ chức chuyến tham quan — Mặc định";

    /**
     * Full default contract HTML. Điều 12 synced with TourCancellationPolicyCalculator
     * and system_policies TOUR_CANCELLATION (gte14 / d7_13 / d3_6 / lt3).
     */
    public static final String DEFAULT_RICH_CONTENT = """
            <p style="text-align:center;margin:0"><b>CỘNG HÒA XÃ HỘI CHỦ NGHĨA VIỆT NAM</b></p>
            <p style="text-align:center;margin:0"><b><u>Độc lập - Tự do - Hạnh phúc</u></b></p>
            <p style="text-align:center;margin:18pt 0 8pt 0"><b style="font-size:14pt">HỢP ĐỒNG DỊCH VỤ TỔ CHỨC CHUYẾN THAM QUAN HỌC SINH</b></p>
            <p style="text-align:center;margin:0"><i>Số: ……/HĐDV-VTK/{{ngay_tham_quan}}</i></p>
            <p>Hôm nay, ngày …… tháng …… năm ……, tại {{dia_chi_b}}, chúng tôi gồm:</p>
            <table>
            <tbody>
            <tr>
            <td width="50%" valign="top">
            <b>BÊN A — BÊN SỬ DỤNG DỊCH VỤ (Nhà trường)</b><br>
            Tên đơn vị: {{ten_truong}}<br>
            Đại diện: {{nguoi_lien_he}}<br>
            Chức vụ: {{chuc_vu_a}}<br>
            Điện thoại: {{dien_thoai_a}}<br>
            (Sau đây gọi là <b>Bên A</b>)
            </td>
            <td width="50%" valign="top">
            <b>BÊN B — BÊN CUNG CẤP DỊCH VỤ</b><br>
            Tên đơn vị: {{ten_cong_ty}}<br>
            Đại diện: {{dai_dien_b}}<br>
            Chức vụ: {{chuc_vu_b}}<br>
            Điện thoại: {{dien_thoai_b}}<br>
            Mã số thuế: {{mst_b}}<br>
            Địa chỉ: {{dia_chi_b}}<br>
            (Sau đây gọi là <b>Bên B</b>)
            </td>
            </tr>
            </tbody>
            </table>
            <p>Căn cứ Bộ luật Dân sự năm 2015; Luật Thương mại năm 2005; các văn bản hướng dẫn liên quan và nhu cầu tổ chức chuyến tham quan của Bên A, hai bên thống nhất ký kết hợp đồng với các điều khoản sau:</p>
            <h2>ĐIỀU 1. ĐỊNH NGHĨA</h2>
            <ol>
            <li><b>Sĩ số dự kiến</b> là số học sinh, giáo viên, phụ huynh ghi tại Điều 3 tại thời điểm ký, dùng để lập kế hoạch, tính tổng giá trị dự kiến và tiền đặt cọc.</li>
            <li><b>Sĩ số thực tế ngày đi</b> là số người tham gia do hướng dẫn viên của Bên B xác nhận tại hiện trường (theo từng xe), có thể kèm ảnh/biên bản hiện trường.</li>
            <li><b>Đơn giá</b> là mức giá/người đã khóa tại Điều 4; không bị thay đổi chỉ vì sĩ số thực tế khác sĩ số dự kiến.</li>
            <li><b>Phụ lục</b> là văn bản do hai bên ký sau chuyến đi để điều chỉnh tăng/giảm giá trị thanh toán hoặc xác nhận không điều chỉnh so với Hợp đồng này. Phụ lục là bộ phận không tách rời của Hợp đồng.</li>
            </ol>
            <h2>ĐIỀU 2. ĐỐI TƯỢNG HỢP ĐỒNG</h2>
            <p>Bên B cung cấp dịch vụ tổ chức chuyến tham quan học sinh cho Bên A theo chương trình, thời gian, đơn giá và điều kiện nêu trong Hợp đồng này và các phụ lục (nếu có). Bên A sử dụng dịch vụ và thanh toán theo Hợp đồng và phụ lục.</p>
            <h2>ĐIỀU 3. NỘI DUNG CHUYẾN ĐI VÀ SĨ SỐ DỰ KIẾN</h2>
            <p>3.1. Khối/lớp đối tượng: <b>{{khoi_lop}}</b>.</p>
            <p>3.2. Ngày tham quan dự kiến: <b>{{ngay_tham_quan}}</b>.</p>
            <p>3.3. Sĩ số dự kiến tại thời điểm ký:</p>
            <table>
            <thead>
            <tr><th>Hạng</th><th>Số lượng dự kiến</th></tr>
            </thead>
            <tbody>
            <tr><td>Học sinh</td><td>{{so_hoc_sinh}}</td></tr>
            <tr><td>Giáo viên đi cùng</td><td>{{so_giao_vien}}</td></tr>
            <tr><td>Phụ huynh đi cùng</td><td>{{so_phu_huynh}}</td></tr>
            </tbody>
            </table>
            <p><i>Sĩ số nêu trên là ước lượng để tổ chức chuyến đi, không phải sĩ số thanh toán cuối cùng, trừ trường hợp hai bên không lập phụ lục theo Điều 6.</i></p>
            <p>3.4. Chương trình/hoạt động: {{danh_sach_hoat_dong}}</p>
            <p>3.5. Thông tin khác: {{thong_tin_khac}}</p>
            <p>3.6. Việc bổ sung học sinh thuộc khối đã đăng ký sau khi ký Hợp đồng không làm vô hiệu Hợp đồng. Sĩ số thanh toán được chốt theo Điều 5 và Điều 6.</p>
            <h2>ĐIỀU 4. ĐƠN GIÁ VÀ GIÁ TRỊ DỰ KIẾN</h2>
            <p>4.1. Đơn giá (đã bao gồm các hạng mục dịch vụ theo chương trình thỏa thuận, chưa gồm phát sinh ngoài phạm vi Hợp đồng):</p>
            <table>
            <thead>
            <tr><th>Hạng</th><th>Đơn giá/người</th><th>Thành tiền dự kiến</th></tr>
            </thead>
            <tbody>
            <tr><td>Học sinh</td><td>{{don_gia}}</td><td>{{thanh_tien_hs}}</td></tr>
            <tr><td>Giáo viên</td><td>{{don_gia_gv}}</td><td>{{thanh_tien_gv}}</td></tr>
            <tr><td>Phụ huynh</td><td>{{don_gia_ph}}</td><td>{{thanh_tien_ph}}</td></tr>
            </tbody>
            </table>
            <p><i>Đơn giá giáo viên/phụ huynh bằng 0 (không) đồng được hiểu là miễn phí (FOC) theo thỏa thuận.</i></p>
            <p>4.2. Tổng giá trị dự kiến: <b>{{tong_gia_tri}}</b> (bằng chữ: ……………………………………).</p>
            <p>4.3. Đơn giá tại khoản 4.1 được giữ nguyên trong suốt thời hạn Hợp đồng. Việc tăng/giảm số người ngày đi chỉ làm thay đổi thành tiền theo công thức:</p>
            <p style="text-align:center"><i>Thành tiền chốt = sĩ số thực tế được hai bên xác nhận × đơn giá tương ứng.</i></p>
            <p>4.4. Tổng giá trị tại khoản 4.2 không bị ghi đè trên Hợp đồng gốc. Mọi điều chỉnh giá trị thanh toán được thể hiện bằng phụ lục.</p>
            <h2>ĐIỀU 5. SĨ SỐ THỰC TẾ NGÀY ĐI</h2>
            <p>5.1. Vào ngày tổ chức, hướng dẫn viên của Bên B xác nhận sĩ số thực tế (học sinh, giáo viên, phụ huynh) theo từng xe và lưu trên hệ thống của Bên B, kèm bằng chứng hiện trường khi có.</p>
            <p>5.2. Bên A (giáo viên phụ trách/đại diện nhà trường) có quyền đối chiếu sĩ số tại hiện trường. Khiếu nại sĩ số phải nêu trong vòng 03 (ba) ngày làm việc kể từ khi kết thúc chuyến đi; quá thời hạn, sĩ số do hướng dẫn viên đã gửi được coi là cơ sở lập phụ lục, trừ trường hợp hai bên có biên bản khác.</p>
            <p>5.3. Người không có mặt ngày đi không tính vào sĩ số thanh toán, trừ hạng đã thỏa thuận tính phí giữ chỗ (nếu có phụ lục/thỏa thuận riêng).</p>
            <h2>ĐIỀU 6. PHỤ LỤC QUYẾT TOÁN — CÔNG NỢ</h2>
            <p>6.1. Sau chuyến đi, Bên B lập phụ lục đối chiếu: sĩ số dự kiến (Hợp đồng) / sĩ số thực tế (hướng dẫn viên) / số chốt thanh toán.</p>
            <p>6.2. Phụ lục có một trong các kết luận:</p>
            <ul>
            <li>Điều chỉnh tăng giá trị (thu thêm);</li>
            <li>Điều chỉnh giảm giá trị (đối trừ/hoàn phần chênh lệch, nếu có);</li>
            <li>Xác nhận không điều chỉnh (thanh toán theo Hợp đồng gốc).</li>
            </ul>
            <p>6.3. Phụ lục được lập thành 02 bản, có giá trị pháp lý như nhau; có hiệu lực kể từ ngày ký. Các điều khoản không nêu trong phụ lục tiếp tục thực hiện theo Hợp đồng này.</p>
            <p>6.4. Nếu không lập phụ lục, hai bên thanh toán theo tổng giá trị dự kiến tại khoản 4.2.</p>
            <h2>ĐIỀU 7. ĐẶT CỌC VÀ THANH TOÁN</h2>
            <p>7.1. Bên A đặt cọc <b>{{phan_tram_coc}}%</b> tổng giá trị dự kiến, tương ứng <b>{{tien_coc}}</b>, trong hạn 05 (năm) ngày làm việc kể từ ngày Hợp đồng có hiệu lực, trừ khi hai bên thỏa thuận khác bằng văn bản.</p>
            <p>7.2. Số còn lại = giá trị sau quyết toán (theo phụ lục, hoặc theo khoản 4.2 nếu không có phụ lục) trừ tiền đặt cọc đã nhận.</p>
            <p>7.3. Bên A thanh toán số còn lại trong hạn 07 (bảy) ngày làm việc kể từ ngày ký phụ lục (hoặc kể từ ngày kết thúc chuyến đi nếu không lập phụ lục), theo hình thức chuyển khoản đến tài khoản do Bên B thông báo.</p>
            <p>7.4. Đặt cọc được đối trừ vào nghĩa vụ thanh toán. Nếu giá trị sau quyết toán thấp hơn tiền đã đặt cọc, Bên B hoàn phần chênh lệch trong hạn 07 (bảy) ngày làm việc kể từ ngày ký phụ lục, trừ khoản được giữ lại theo Điều 12 (nếu có).</p>
            <p>7.5. Chậm thanh toán: Bên A chịu lãi chậm trả theo mức lãi suất quy định tại khoản 2 Điều 357 Bộ luật Dân sự năm 2015, tính trên số tiền chậm trả cho từng ngày chậm.</p>
            <h2>ĐIỀU 8. NGHĨA VỤ CỦA BÊN A</h2>
            <ol>
            <li>Cung cấp thông tin học sinh, giáo viên, phụ huynh, liên hệ phụ huynh trung thực, đầy đủ, đúng hạn để tổ chức chuyến đi và liên lạc khẩn cấp.</li>
            <li>Bảo đảm học sinh có sự đồng thuận/ủy quyền của cha mẹ, người giám hộ theo quy định nhà trường và pháp luật.</li>
            <li>Phân công giáo viên phụ trách; phối hợp điểm danh, kiểm soát sĩ số, xử lý tình huống tại hiện trường.</li>
            <li>Thanh toán đúng hạn theo Điều 7.</li>
            <li>Nhắc học sinh chấp hành nội quy an toàn, không tự ý tách đoàn.</li>
            </ol>
            <h2>ĐIỀU 9. NGHĨA VỤ CỦA BÊN B</h2>
            <ol>
            <li>Tổ chức chuyến đi theo chương trình đã thỏa thuận; bố trí hướng dẫn viên, phương tiện, địa điểm theo kế hoạch vận hành.</li>
            <li>Thực hiện kiểm soát sĩ số thực tế ngày đi và lập phụ lục theo Điều 5, Điều 6.</li>
            <li>Bảo mật dữ liệu học sinh, phụ huynh; chỉ dùng cho mục đích tổ chức chuyến đi, an toàn và thanh toán.</li>
            <li>Thông báo kịp thời cho Bên A khi có sự cố, chậm tiến độ, thay đổi bắt buộc vì lý do khách quan.</li>
            <li>Không tự ý ghi đè số liệu, giá trị đã chốt trên Hợp đồng gốc.</li>
            </ol>
            <h2>ĐIỀU 10. AN TOÀN VÀ TRẺ EM</h2>
            <p>10.1. Hai bên phối hợp bảo đảm an toàn tính mạng, sức khỏe học sinh trong suốt chuyến đi.</p>
            <p>10.2. Bên B không cam kết thiết bị định vị gắn trên từng học sinh hay từng xe. Việc theo dõi vị trí (nếu có) dựa trên thiết bị/điện thoại của hướng dẫn viên đang cầm và phụ thuộc pin, sóng, việc hướng dẫn viên có mặt cùng nhóm.</p>
            <p>10.3. Sự cố y tế, thất lạc, chậm giờ được ghi nhận, xử lý và thông báo theo quy trình hiện trường của Bên B và nội quy nhà trường. Chi phí y tế phát sinh ngoài phạm vi dịch vụ do Bên A hoặc cha mẹ học sinh chịu, trừ trường hợp lỗi của Bên B được xác định bằng biên bản.</p>
            <h2>ĐIỀU 11. THAY ĐỔI CHƯƠNG TRÌNH</h2>
            <p>Thay đổi ngày đi, hành trình, số xe hoặc hạng mục ngoài phạm vi Điều 3 phải được hai bên thỏa thuận bằng văn bản (email/phụ lục). Chi phí phát sinh (nếu có) do bên đề nghị chịu, trừ bất khả kháng.</p>
            <h2>ĐIỀU 12. HỦY BỎ VÀ CHẤM DỨT</h2>
            <p>12.1. Hủy trước ngày đi từ 14 ngày trở lên: Bên B hoàn 100% số Bên A đã thanh toán, trừ phí cố định đã thông báo trước (nếu có).</p>
            <p>12.2. Hủy trước ngày đi từ 07 đến 13 ngày: Bên B giữ 50% tiền đặt cọc; hoàn phần còn lại của số đã thu.</p>
            <p>12.3. Hủy trước ngày đi từ 03 đến 06 ngày: Bên B giữ 100% tiền đặt cọc; hoàn phần đã thu vượt cọc (nếu có).</p>
            <p>12.4. Hủy dưới 03 ngày trước ngày đi hoặc không xuất phát vì lý do thuộc Bên A: không hoàn.</p>
            <p>12.5. Hủy vì lỗi Bên B hoặc bất khả kháng làm không thực hiện được chuyến đi: Bên B hoàn toàn bộ số Bên A đã thanh toán trong 07 ngày làm việc, trừ chi phí bắt buộc không hoàn lại đã thông báo trước (nếu có).</p>
            <p><i>{{tom_tat_chinh_sach_huy}}</i></p>
            <h2>ĐIỀU 13. BẢO MẬT VÀ DỮ LIỆU CÁ NHÂN</h2>
            <p>Hai bên cam kết không tiết lộ thông tin học sinh, phụ huynh, giá, điều khoản thương mại cho bên thứ ba, trừ khi pháp luật yêu cầu hoặc để thực hiện Hợp đồng (vận chuyển, bảo hiểm, cơ quan nhà nước). Thời hạn bảo mật: 03 năm sau khi Hợp đồng hết hiệu lực.</p>
            <h2>ĐIỀU 14. BẤT KHẢ KHÁNG</h2>
            <p>Sự kiện bất khả kháng gồm thiên tai, dịch bệnh, quyết định của cơ quan nhà nước, gián đoạn giao thông hoặc sự kiện khác ngoài tầm kiểm soát hợp lý. Bên bị ảnh hưởng phải thông báo trong 24 giờ và phối hợp xếp lại lịch hoặc thanh lý theo Điều 12.5.</p>
            <h2>ĐIỀU 15. LUẬT ÁP DỤNG VÀ GIẢI QUYẾT TRANH CHẤP</h2>
            <p>15.1. Hợp đồng này được giải thích và thực hiện theo pháp luật nước Cộng hòa xã hội chủ nghĩa Việt Nam.</p>
            <p>15.2. Mọi tranh chấp được giải quyết trước hết bằng thương lượng. Không thương lượng được trong 15 ngày làm việc thì tranh chấp được đưa ra Tòa án nhân dân có thẩm quyền tại nơi Bên B có trụ sở.</p>
            <h2>ĐIỀU 16. ĐIỀU KHOẢN CHUNG</h2>
            <p>16.1. Hợp đồng có hiệu lực kể từ ngày đại diện hợp pháp hai bên ký (và đóng dấu, nếu có) cho đến khi hoàn thành nghĩa vụ thanh toán và thanh lý, trừ điều khoản bảo mật.</p>
            <p>16.2. Hợp đồng được lập thành 02 (hai) bản có giá trị pháp lý như nhau; mỗi bên giữ 01 bản. Bản điện tử/scan có chữ ký có giá trị đối chiếu cho đến khi đổi bản gốc.</p>
            <p>16.3. Phụ lục, biên bản sĩ số, biên bản sự cố (nếu có) là phần không tách rời của Hợp đồng.</p>
            <p>16.4. Nếu một điều khoản vô hiệu, các điều khoản còn lại vẫn có hiệu lực.</p>
            <p>Hai bên đã đọc, hiểu và đồng ý toàn bộ nội dung Hợp đồng, ký tên dưới đây.</p>
            <table style="margin-top:28pt">
            <tbody>
            <tr>
            <td width="50%" style="text-align:center;border:none" valign="top">
            <b>ĐẠI DIỆN BÊN A</b><br>
            <i>(Ký, ghi rõ họ tên, đóng dấu nếu có)</i><br><br><br><br>
            {{nguoi_lien_he}}
            </td>
            <td width="50%" style="text-align:center;border:none" valign="top">
            <b>ĐẠI DIỆN BÊN B</b><br>
            <i>(Ký, ghi rõ họ tên, đóng dấu)</i><br><br><br><br>
            {{dai_dien_b}}
            </td>
            </tr>
            </tbody>
            </table>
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
