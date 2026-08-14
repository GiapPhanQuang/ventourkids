package com.ventourkids.features.roster.service;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

/**
 * Builds the school/operator Excel template for roster import (Vietnamese headers).
 */
@Service
public class RosterTemplateDownloadService {
    private static final String[] STUDENT_HEADERS = {
            "TT",
            "Họ và tên HS",
            "Ngày sinh",
            "Lớp",
            "Mã định danh",
            "Tên phụ huynh",
            "SĐT phụ huynh",
            "Email liên hệ",
            "Lưu ý đặc biệt",
            "Dị ứng thực phẩm",
            "Số xe",
            "Loại Xe"
    };

    // Một sheet gộp: dòng có "Ngày sinh" = PH/GVCN/GV → người đi kèm.
    // Cột "Email liên hệ": HS = email PH; dòng người lớn = email của chính họ (ghi thẳng accompanying).
    private static final String[][] SAMPLE_ROWS = {
            { "1", "Nguyễn Văn An", "15/03/2015", "5A", "001234567890", "Nguyễn Thị Bình", "0912345678", "binh@example.com", "Lưu ý khi dùng bữa", "Hải sản", "Xe 01", "Xe 45 chỗ" },
            { "2", "Trần Thị Bích", "20/07/2015", "5A", "001234567891", "Trần Văn Nam", "0987654321", "nam@example.com", "", "", "Xe 01", "Xe 45 chỗ" },
            { "3", "Lê Thị Hoa", "PH", "5A", "", "", "0901234567", "hoa.parent@example.com", "Phụ huynh đi kèm lớp 5A", "", "Xe 01", "Xe 45 chỗ" },
            { "4", "Võ Thị Minh", "GVCN", "5A", "", "", "0911222333", "minh.gvcn@example.com", "Giáo viên chủ nhiệm đi cùng", "", "Xe 01", "Xe 45 chỗ" },
            { "5", "Phạm Văn Long", "GV", "5B", "", "", "0933444555", "long.gv@example.com", "Giáo viên đi cùng", "", "Xe 02", "Xe 29 chỗ" }
    };

    private static final int[] COLUMN_WIDTHS = {
            8, 28, 16, 14, 20, 26, 20, 30, 32, 28, 18, 20
    };

    public byte[] buildStudentRosterTemplate() {
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerFont.setColor(IndexedColors.WHITE.getIndex());
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            Sheet students = workbook.createSheet("Danh sách học sinh");
            writeHeader(students, STUDENT_HEADERS, headerStyle);
            for (int i = 0; i < SAMPLE_ROWS.length; i++) {
                writeRow(students, i + 1, SAMPLE_ROWS[i]);
            }
            for (int i = 0; i < STUDENT_HEADERS.length; i++) {
                students.setColumnWidth(i, COLUMN_WIDTHS[i] * 256);
            }
            students.createFreezePane(0, 1);
            students.setAutoFilter(new org.apache.poi.ss.util.CellRangeAddress(0, 0, 0, STUDENT_HEADERS.length - 1));

            workbook.write(out);
            return out.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to build roster template", exception);
        }
    }

    private void writeHeader(Sheet sheet, String[] headers, CellStyle style) {
        Row row = sheet.createRow(0);
        for (int i = 0; i < headers.length; i++) {
            Cell cell = row.createCell(i);
            cell.setCellValue(headers[i]);
            cell.setCellStyle(style);
        }
    }

    private void writeRow(Sheet sheet, int rowIndex, String[] values) {
        Row row = sheet.createRow(rowIndex);
        for (int i = 0; i < values.length; i++) {
            row.createCell(i).setCellValue(values[i]);
        }
    }
}
