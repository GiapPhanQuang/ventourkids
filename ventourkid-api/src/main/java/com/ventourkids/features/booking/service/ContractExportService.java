package com.ventourkids.features.booking.service;

import com.ventourkids.features.booking.entity.Contract;
import org.apache.poi.xwpf.usermodel.ParagraphAlignment;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Render snapshot hợp đồng thành HTML hoặc DOCX. DOCX giữ các thành phần TinyMCE được hệ thống hỗ trợ:
 * heading, đoạn, định dạng chữ và bảng; dùng Times New Roman 13pt để Sales có thể in/ký ngay.
 */
@Service
public class ContractExportService {

    private static final String BLANK = "................";

    private final ContractTemplateService contractTemplateService;

    public ContractExportService(ContractTemplateService contractTemplateService) {
        this.contractTemplateService = contractTemplateService;
    }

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

    /**
     * DOCX thực: cùng HTML snapshot TinyMCE đang xem ở Sales, không phải HTML đổi đuôi .doc.
     * Chuyển các thành phần mẫu được hỗ trợ (heading, đoạn, chữ đậm/nghiêng/gạch chân, bảng) sang OOXML.
     */
    public byte[] renderDocx(Contract contract) {
        return renderDocxFromHtml(renderHtml(contract));
    }

    public byte[] renderDocFromHtml(String html) {
        byte[] body = html.getBytes(StandardCharsets.UTF_8);
        byte[] bom = { (byte) 0xEF, (byte) 0xBB, (byte) 0xBF };
        byte[] out = new byte[bom.length + body.length];
        System.arraycopy(bom, 0, out, 0, bom.length);
        System.arraycopy(body, 0, out, bom.length, body.length);
        return out;
    }

    public byte[] renderDocxFromHtml(String html) {
        try (XWPFDocument document = new XWPFDocument(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            org.jsoup.nodes.Document parsed = Jsoup.parse(html == null ? "" : html);
            for (Element element : parsed.body().children()) {
                appendBlock(document, element);
            }
            document.write(output);
            return output.toByteArray();
        } catch (IOException exception) {
            throw new UncheckedIOException("Không thể tạo tệp DOCX", exception);
        }
    }

    private void appendBlock(XWPFDocument document, Element element) {
        switch (element.tagName().toLowerCase()) {
            case "h1", "h2", "h3", "p", "li", "div" -> {
                XWPFParagraph paragraph = document.createParagraph();
                if (element.tagName().equalsIgnoreCase("h1") || element.attr("style").replace(" ", "").contains("text-align:center")) {
                    paragraph.setAlignment(ParagraphAlignment.CENTER);
                }
                if (element.tagName().equalsIgnoreCase("h1")) paragraph.setSpacingAfter(180);
                if (element.tagName().matches("h[1-3]")) paragraph.setSpacingBefore(180);
                
                if (element.tagName().equalsIgnoreCase("li")) {
                    Element parent = element.parent();
                    XWPFRun run = paragraph.createRun();
                    if (parent != null && parent.tagName().equalsIgnoreCase("ol")) {
                        run.setText((element.elementSiblingIndex() + 1) + ". ");
                    } else {
                        run.setText("• ");
                    }
                }
                
                appendInline(paragraph, element, false, false, false);
            }
            case "table" -> appendTable(document, element);
            default -> {
                for (Element child : element.children()) appendBlock(document, child);
            }
        }
    }

    private void appendTable(XWPFDocument document, Element source) {
        List<Element> rows = new ArrayList<>();
        for (Element child : source.children()) {
            if ("tr".equalsIgnoreCase(child.tagName())) rows.add(child);
            if ("tbody".equalsIgnoreCase(child.tagName())) {
                for (Element row : child.children()) if ("tr".equalsIgnoreCase(row.tagName())) rows.add(row);
            }
        }
        if (rows.isEmpty()) return;
        int columns = rows.stream().mapToInt(row -> (int) row.children().stream()
                .filter(cell -> "th".equalsIgnoreCase(cell.tagName()) || "td".equalsIgnoreCase(cell.tagName())).count())
                .max().orElse(1);
        XWPFTable table = document.createTable(rows.size(), columns);
        table.setWidth("100%");
        table.setCellMargins(50, 100, 50, 100);
        for (int rowIndex = 0; rowIndex < rows.size(); rowIndex++) {
            Element sourceRow = rows.get(rowIndex);
            XWPFTableRow row = table.getRow(rowIndex);
            List<Element> cells = new ArrayList<>();
            for (Element child : sourceRow.children()) {
                if ("th".equalsIgnoreCase(child.tagName()) || "td".equalsIgnoreCase(child.tagName())) cells.add(child);
            }
            for (int index = 0; index < cells.size(); index++) {
                XWPFTableCell cell = row.getCell(index);
                if (cells.get(index).hasAttr("width")) {
                    cell.setWidth(cells.get(index).attr("width"));
                }
                cell.removeParagraph(0);
                XWPFParagraph paragraph = cell.addParagraph();
                if (cells.get(index).attr("style").replace(" ", "").contains("text-align:center")) {
                    paragraph.setAlignment(ParagraphAlignment.CENTER);
                }
                appendInline(paragraph, cells.get(index), false, false, false);
            }
        }
    }

    private void appendInline(XWPFParagraph paragraph, Node node, boolean bold, boolean italic, boolean underline) {
        if (node instanceof TextNode textNode) {
            if (!textNode.text().isEmpty()) {
                XWPFRun run = paragraph.createRun();
                run.setFontFamily("Times New Roman");
                run.setFontSize(13);
                run.setBold(bold);
                run.setItalic(italic);
                run.setUnderline(underline ? org.apache.poi.xwpf.usermodel.UnderlinePatterns.SINGLE
                        : org.apache.poi.xwpf.usermodel.UnderlinePatterns.NONE);
                run.setText(textNode.text());
            }
            return;
        }
        if (!(node instanceof Element element)) return;
        if ("br".equalsIgnoreCase(element.tagName())) {
            paragraph.createRun().addBreak();
            return;
        }
        
        String style = element.attr("style").replace(" ", "").toLowerCase();
        boolean nextBold = bold || element.tagName().matches("(?i)strong|b");
        boolean nextItalic = italic || element.tagName().matches("(?i)em|i");
        boolean nextUnderline = underline || element.tagName().equalsIgnoreCase("u") || style.contains("text-decoration:underline");
        
        for (Node child : element.childNodes()) appendInline(paragraph, child, nextBold, nextItalic, nextUnderline);
    }

    String renderHtml(Contract contract) {
        Map<String, String> vars = variablesFor(contract);

        // Rich templates are authored by Tour Manager in TinyMCE and snapshotted on the contract.
        // They already contain the full document layout, including signature blocks when desired.
        if (contract.getContent() != null && contract.getContent().trim().startsWith("<")) {
            return "<html xmlns=\"http://www.w3.org/TR/REC-html40\"><head><meta charset=\"utf-8\">"
                    + "<style>@page{size:21cm 29.7cm;margin:2cm 2cm 2cm 3cm;}"
                    + "body{font-family:'Times New Roman',serif;font-size:13pt;line-height:1.5;}</style>"
                    + "</head><body>" + ContractTemplateService.resolvePlaceholders(contract.getContent(), vars)
                    + "</body></html>";
        }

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

        if (contract.getContent() != null) {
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

    private Map<String, String> variablesFor(Contract contract) {
        Map<String, String> vars = new HashMap<>();
        if (contract.getVariables() != null) {
            vars.putAll(contract.getVariables());
        }
        if (contract.getBookingVersion() != null) {
            Map<String, String> live = contractTemplateService.resolveVariables(contract.getBookingVersion());
            if (live != null) {
                vars.putAll(live);
            }
        }
        return vars;
    }

    private static String value(Map<String, String> vars, String key) {
        String v = vars != null ? vars.get(key) : null;
        return v != null && !v.isBlank() ? v : BLANK;
    }

    private static String escape(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
