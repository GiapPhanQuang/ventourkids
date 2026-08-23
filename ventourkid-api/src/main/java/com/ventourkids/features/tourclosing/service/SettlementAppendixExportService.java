package com.ventourkids.features.tourclosing.service;

import com.ventourkids.features.booking.pricing.ProposalMoney;
import com.ventourkids.features.tourclosing.entity.SettlementMoneySnapshot;
import com.ventourkids.features.tourclosing.entity.TourSettlementOutcome;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Phụ lục hợp đồng (file pháp lý in/ký): quốc hiệu, hai bên, bảng sĩ số–tiền, chữ ký.
 * Cùng kiểu HTML/DOCX với hợp đồng gốc.
 */
@Service
public class SettlementAppendixExportService {

    private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy").withZone(VN);
    private static final DateTimeFormatter LONG_DATE = DateTimeFormatter.ofPattern("'ngày' dd 'tháng' MM 'năm' yyyy").withZone(VN);

    public String renderHtml(
            UUID settlementId,
            UUID contractId,
            Map<String, String> parties,
            SettlementMoneySnapshot contracted,
            SettlementMoneySnapshot actual,
            SettlementMoneySnapshot billed,
            TourSettlementOutcome outcome,
            String note,
            Instant signedAt,
            boolean draft) {
        SettlementMoneySnapshot c = contracted != null ? contracted : new SettlementMoneySnapshot();
        SettlementMoneySnapshot a = actual != null ? actual : new SettlementMoneySnapshot();
        SettlementMoneySnapshot b = billed != null ? billed : new SettlementMoneySnapshot();

        BigDecimal delta = money(b.getTotal()).subtract(money(c.getTotal()));
        BigDecimal remaining = b.remainingAfterDeposit();
        String number = appendixNumber(settlementId);
        String title = titleOf(outcome, draft);
        Instant when = signedAt != null ? signedAt : Instant.now();

        StringBuilder sb = new StringBuilder();
        sb.append("<html xmlns:o=\"urn:schemas-microsoft-com:office:office\" ")
                .append("xmlns:w=\"urn:schemas-microsoft-com:office:word\" xmlns=\"http://www.w3.org/TR/REC-html40\">")
                .append("<head><meta charset=\"utf-8\"><title>").append(esc(title)).append("</title><style>")
                .append("@page{size:21cm 29.7cm;margin:2cm 2cm 2cm 3cm;} ")
                .append("body{font-family:'Times New Roman',serif;font-size:13pt;line-height:1.5;} ")
                .append("p{margin:6pt 0;} h1,h2{font-size:14pt;} ")
                .append("table{width:100%;border-collapse:collapse;margin:8pt 0;} ")
                .append("th,td{border:1px solid #333;padding:4pt 6pt;vertical-align:top;} ")
                .append("th{background:#f3f3f3;text-align:center;} ")
                .append("</style></head><body>");

        sb.append("<p style=\"text-align:center\"><b>CỘNG HÒA XÃ HỘI CHỦ NGHĨA VIỆT NAM</b><br>")
                .append("<b><u>Độc lập - Tự do - Hạnh phúc</u></b></p>");
        if (draft) {
            sb.append("<p style=\"text-align:center;color:#b91c1c\"><b>DỰ THẢO — CHƯA CÓ GIÁ TRỊ PHÁP LÝ</b></p>");
        }
        sb.append("<h1 style=\"text-align:center\">").append(esc(title)).append("</h1>");
        sb.append("<p style=\"text-align:center\"><i>Số: ").append(esc(number)).append("</i></p>");
        if (contractId != null) {
            sb.append("<p style=\"text-align:center\"><i>Đính kèm Hợp đồng dịch vụ tổ chức chuyến tham quan ")
                    .append("(mã ").append(esc(contractId.toString().substring(0, 8).toUpperCase())).append(")</i></p>");
        }
        sb.append("<p>Hôm nay, ").append(esc(LONG_DATE.format(when))).append(", hai bên gồm:</p>");

        sb.append("<table><tr>")
                .append("<td width=\"50%\"><b>BÊN A — BÊN SỬ DỤNG DỊCH VỤ</b><br>")
                .append("Đơn vị: ").append(esc(party(parties, "ten_truong"))).append("<br>")
                .append("Đại diện: ").append(esc(party(parties, "nguoi_lien_he"))).append("<br>")
                .append("Chức vụ: ").append(esc(party(parties, "chuc_vu_a"))).append("<br>")
                .append("Điện thoại: ").append(esc(party(parties, "dien_thoai_a"))).append("</td>")
                .append("<td width=\"50%\"><b>BÊN B — BÊN CUNG CẤP DỊCH VỤ</b><br>")
                .append("Đơn vị: ").append(esc(party(parties, "ten_cong_ty"))).append("<br>")
                .append("Đại diện: ").append(esc(party(parties, "dai_dien_b"))).append("<br>")
                .append("Chức vụ: ").append(esc(party(parties, "chuc_vu_b"))).append("<br>")
                .append("Điện thoại: ").append(esc(party(parties, "dien_thoai_b"))).append("<br>")
                .append("Mã số thuế: ").append(esc(party(parties, "mst_b"))).append("<br>")
                .append("Địa chỉ: ").append(esc(party(parties, "dia_chi_b"))).append("</td>")
                .append("</tr></table>");

        sb.append("<h2>Điều 1. Cơ sở lập phụ lục</h2>");
        sb.append("<p>Phụ lục này được lập trên cơ sở sĩ số thực tế ngày tổ chức chuyến đi do hướng dẫn viên ")
                .append("xác nhận (kèm bằng chứng hiện trường khi có), đối chiếu với sĩ số và đơn giá đã ghi ")
                .append("trong hợp đồng gốc. Phụ lục không thay thế các điều khoản khác của hợp đồng gốc, ")
                .append("chỉ điều chỉnh giá trị thanh toán theo Điều 2.</p>");
        sb.append("<p>Ngày tham quan: ").append(esc(party(parties, "ngay_tham_quan"))).append(". ")
                .append("Khối lớp: ").append(esc(party(parties, "khoi_lop"))).append(".</p>");

        sb.append("<h2>Điều 2. Sĩ số và giá trị thanh toán</h2>");
        sb.append("<table><tr>")
                .append("<th>Hạng</th><th>Hợp đồng gốc</th><th>Thực tế ngày đi (HDV)</th>")
                .append("<th>Chốt thanh toán</th><th>Đơn giá</th><th>Thành tiền chốt</th></tr>");
        line(sb, "Học sinh", c.getStudents(), a.getStudents(), b.getStudents(), b.getPricePerStudent());
        line(sb, "Giáo viên", c.getTeachers(), a.getTeachers(), b.getTeachers(), b.getPricePerTeacher());
        line(sb, "Phụ huynh", c.getParents(), a.getParents(), b.getParents(), b.getPricePerParent());
        sb.append("</table>");

        sb.append("<table>");
        row(sb, "Tổng giá trị hợp đồng gốc", formatMoney(c.getTotal()));
        row(sb, "Tổng giá trị sau quyết toán (chốt thanh toán)", formatMoney(b.getTotal()));
        row(sb, "Chênh lệch so với hợp đồng gốc", formatDelta(delta));
        row(sb, "Tiền cọc đã nhận", formatMoney(c.getDepositAmount()));
        row(sb, "Công nợ còn lại (sau cọc)", formatMoney(remaining));
        sb.append("</table>");

        if (note != null && !note.isBlank()) {
            sb.append("<p><b>Lý do điều chỉnh:</b> ").append(esc(note.trim())).append("</p>");
        }
        sb.append("<p>").append(esc(outcomeClause(outcome, delta))).append("</p>");

        sb.append("<h2>Điều 3. Thanh toán và hiệu lực</h2>");
        sb.append("<p>Bên A thanh toán cho Bên B theo tổng giá trị sau quyết toán nêu tại Điều 2, trừ tiền cọc đã nhận. ")
                .append("Phụ lục có hiệu lực kể từ ngày ký. Các nội dung không nêu tại phụ lục này tiếp tục thực hiện ")
                .append("theo hợp đồng gốc.</p>");
        sb.append("<p>Phụ lục được lập thành 02 (hai) bản có giá trị pháp lý như nhau; mỗi bên giữ 01 bản.</p>");

        sb.append("<table style=\"margin-top:28pt;border:none\"><tr>")
                .append("<td width=\"50%\" style=\"text-align:center;border:none\"><b>ĐẠI DIỆN BÊN A</b><br>")
                .append("<i>(Ký, ghi rõ họ tên, đóng dấu nếu có)</i></td>")
                .append("<td width=\"50%\" style=\"text-align:center;border:none\"><b>ĐẠI DIỆN BÊN B</b><br>")
                .append("<i>(Ký, ghi rõ họ tên, đóng dấu)</i></td>")
                .append("</tr></table>");
        sb.append("<p style=\"margin-top:24pt;font-size:11pt\"><i>Ngày lập: ")
                .append(esc(DATE.format(when))).append("</i></p>");
        sb.append("</body></html>");
        return sb.toString();
    }

    private static void line(
            StringBuilder sb, String label, int contracted, int actual, int billed, BigDecimal unit) {
        BigDecimal amount = ProposalMoney.line(billed, unit);
        sb.append("<tr><td>").append(esc(label)).append("</td><td style=\"text-align:center\">").append(contracted)
                .append("</td><td style=\"text-align:center\">").append(actual)
                .append("</td><td style=\"text-align:center\">").append(billed)
                .append("</td><td>").append(esc(formatMoney(unit)))
                .append("</td><td>").append(esc(formatMoney(amount))).append("</td></tr>");
    }

    private static void row(StringBuilder sb, String label, String value) {
        sb.append("<tr><td>").append(esc(label)).append("</td><td><b>").append(esc(value)).append("</b></td></tr>");
    }

    private static String titleOf(TourSettlementOutcome outcome, boolean draft) {
        if (draft) {
            return "PHỤ LỤC HỢP ĐỒNG (DỰ THẢO)";
        }
        if (outcome == TourSettlementOutcome.APPENDIX_INCREASE) {
            return "PHỤ LỤC HỢP ĐỒNG ĐIỀU CHỈNH TĂNG GIÁ TRỊ";
        }
        if (outcome == TourSettlementOutcome.APPENDIX_DECREASE) {
            return "PHỤ LỤC HỢP ĐỒNG ĐIỀU CHỈNH GIẢM GIÁ TRỊ";
        }
        return "PHỤ LỤC XÁC NHẬN KHÔNG ĐIỀU CHỈNH GIÁ TRỊ HỢP ĐỒNG";
    }

    private static String outcomeClause(TourSettlementOutcome outcome, BigDecimal delta) {
        if (outcome == TourSettlementOutcome.APPENDIX_INCREASE) {
            return "Hai bên thống nhất điều chỉnh tăng giá trị hợp đồng bằng khoản chênh lệch nêu trên. Bên A thanh toán thêm khoản này cho Bên B.";
        }
        if (outcome == TourSettlementOutcome.APPENDIX_DECREASE) {
            return "Hai bên thống nhất điều chỉnh giảm giá trị hợp đồng bằng khoản chênh lệch nêu trên. Phần đã nộp vượt (nếu có) được đối trừ vào công nợ hoặc hoàn theo thỏa thuận.";
        }
        if (delta.signum() == 0) {
            return "Hai bên xác nhận sĩ số ngày đi không làm thay đổi giá trị hợp đồng gốc. Bên A thanh toán theo hợp đồng gốc.";
        }
        return "Hai bên thống nhất giá trị thanh toán theo cột chốt tại Điều 2.";
    }

    private static String appendixNumber(UUID settlementId) {
        String suffix = settlementId == null
                ? "NHAP"
                : settlementId.toString().substring(0, 8).toUpperCase();
        return "PL-" + suffix + "/HĐDV-VTK";
    }

    private static String party(Map<String, String> parties, String key) {
        if (parties == null) {
            return "................";
        }
        String value = parties.get(key);
        return value != null && !value.isBlank() ? value : "................";
    }

    private static BigDecimal money(BigDecimal value) {
        return ProposalMoney.nz(value).setScale(2, RoundingMode.HALF_UP);
    }

    static String formatMoney(BigDecimal amount) {
        return NumberFormat.getInstance(Locale.forLanguageTag("vi-VN")).format(ProposalMoney.nz(amount)) + " VND";
    }

    private static String formatDelta(BigDecimal delta) {
        BigDecimal value = money(delta);
        if (value.signum() > 0) {
            return "+" + formatMoney(value) + " (thu thêm)";
        }
        if (value.signum() < 0) {
            return formatMoney(value) + " (giảm / đối trừ)";
        }
        return formatMoney(value) + " (không đổi)";
    }

    private static String esc(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
