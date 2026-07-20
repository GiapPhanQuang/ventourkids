package com.ventourkids.features.booking.service;

import com.ventourkids.features.booking.entity.Contract;
import com.ventourkids.features.booking.entity.ContractClauseSnapshot;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * Render hợp đồng ra file Word `.doc` (ADR-ALT-03, Phase 1 — kỹ thuật HTML-in-.doc, 0 dependency:
 * Word/Google Docs/LibreOffice mở được HTML có namespace mso). Khác bản FE cũ (bọc <pre> thô):
 * render HTML NGỮ NGHĨA — quốc hiệu căn giữa + đậm, heading điều khoản đậm, bảng 2 cột thông tin
 * hai bên + khối chữ ký, Times New Roman 13pt giãn dòng 1.5 — để sale không phải "trang điểm" tay.
 * Phase 3 sẽ thay bằng poi-tl .docx skeleton (logo/header/footer chuẩn brand).
 */
@Service
public class ContractExportService {

    private static final String BLANK = "................";

    /** Byte content của file .doc (UTF-8 + BOM để Word đọc đúng tiếng Việt có dấu). */
    public byte[] renderDoc(Contract contract) {
        String html = renderHtml(contract);
        byte[] body = html.getBytes(StandardCharsets.UTF_8);
        byte[] bom = { (byte) 0xEF, (byte) 0xBB, (byte) 0xBF };
        byte[] out = new byte[bom.length + body.length];
        System.arraycopy(bom, 0, out, 0, bom.length);
        System.arraycopy(body, 0, out, bom.length, body.length);
        return out;
    }

    String renderHtml(Contract contract) {
        Map<String, String> vars = contract.getVariables();
        List<ContractClauseSnapshot> clauses = contract.getClauses();

        StringBuilder sb = new StringBuilder();
        sb.append("<html xmlns:o=\"urn:schemas-microsoft-com:office:office\" ")
                .append("xmlns:w=\"urn:schemas-microsoft-com:office:word\" xmlns=\"http://www.w3.org/TR/REC-html40\">")
                .append("<head><meta charset=\"utf-8\"><title>Hợp đồng</title><style>")
                .append("@page{size:21cm 29.7cm;margin:2cm 2cm 2cm 3cm;} ")
                .append("body{font-family:'Times New Roman',serif;font-size:13pt;line-height:1.5;} ")
                .append("p{margin:6pt 0;} h3{font-size:13pt;margin:12pt 0 6pt 0;} ")
                .append("table{width:100%;border-collapse:collapse;} td{vertical-align:top;padding:2pt 4pt;}")
                .append("</style></head><body>");

        // Quốc hiệu + tiêu đề
        sb.append("<p style=\"text-align:center\"><b>CỘNG HÒA XÃ HỘI CHỦ NGHĨA VIỆT NAM</b><br>")
                .append("<b><u>Độc lập - Tự do - Hạnh phúc</u></b></p>")
                .append("<p style=\"text-align:center;margin-top:14pt\"><b style=\"font-size:14pt\">HỢP ĐỒNG DỊCH VỤ TỔ CHỨC CHUYẾN THAM QUAN</b><br>")
                .append("<i>Số: ......../HĐDV-VTK</i></p>")
                .append("<p>Hôm nay, ngày ...... tháng ...... năm ............, tại ")
                .append(BLANK).append(", chúng tôi gồm:</p>");

        // Hai bên — bảng 2 cột
        sb.append("<table><tr>")
                .append("<td width=\"50%\"><b>BÊN A (BÊN SỬ DỤNG DỊCH VỤ)</b><br>")
                .append("Đơn vị: ").append(escape(value(vars, "ten_truong"))).append("<br>")
                .append("Đại diện: ").append(escape(value(vars, "nguoi_lien_he"))).append("<br>")
                .append("Chức vụ: ").append(escape(value(vars, "chuc_vu_a"))).append("<br>")
                .append("Điện thoại: ").append(escape(value(vars, "dien_thoai_a"))).append("</td>")
                .append("<td width=\"50%\"><b>BÊN B (BÊN CUNG CẤP DỊCH VỤ)</b><br>")
                .append("Đơn vị: ").append(escape(value(vars, "ten_cong_ty"))).append("<br>")
                .append("Đại diện: ").append(escape(value(vars, "dai_dien_b"))).append("<br>")
                .append("Chức vụ: ").append(escape(value(vars, "chuc_vu_b"))).append("<br>")
                .append("Điện thoại: ").append(escape(value(vars, "dien_thoai_b"))).append("<br>")
                .append("Mã số thuế: ").append(escape(value(vars, "mst_b"))).append("<br>")
                .append("Địa chỉ: ").append(escape(value(vars, "dia_chi_b"))).append("</td>")
                .append("</tr></table>")
                .append("<p>Hai bên thống nhất ký kết hợp đồng với các điều khoản sau:</p>");

        // Điều khoản
        if (clauses != null && !clauses.isEmpty()) {
            int index = 1;
            for (ContractClauseSnapshot clause : clauses) {
                sb.append("<h3><b>ĐIỀU ").append(index++).append(". ")
                        .append(escape(clause.getHeading())).append("</b></h3>");
                String body = ContractTemplateService.resolvePlaceholders(clause.getBody(), vars);
                sb.append("<p>").append(escape(body).replace("\n", "<br>")).append("</p>");
            }
        } else if (contract.getContent() != null) {
            // Hợp đồng legacy/tự soạn — không có clause, in nguyên văn.
            sb.append("<p>").append(escape(contract.getContent()).replace("\n", "<br>")).append("</p>");
        }

        // Khối chữ ký — bảng 2 cột căn giữa
        sb.append("<table style=\"margin-top:28pt\"><tr>")
                .append("<td width=\"50%\" style=\"text-align:center\"><b>ĐẠI DIỆN BÊN A</b><br><i>(Ký, ghi rõ họ tên)</i></td>")
                .append("<td width=\"50%\" style=\"text-align:center\"><b>ĐẠI DIỆN BÊN B</b><br><i>(Ký, ghi rõ họ tên)</i></td>")
                .append("</tr></table>");

        sb.append("</body></html>");
        return sb.toString();
    }

    private static String value(Map<String, String> vars, String key) {
        String v = vars != null ? vars.get(key) : null;
        return v != null && !v.isBlank() ? v : BLANK;
    }

    private static String escape(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
