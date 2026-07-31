package com.ventourkids.features.roster.service;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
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
            "Họ tên",
            "Ngày sinh",
            "Lớp",
            "SĐT phụ huynh",
            "Mã định danh",
            "Mã HS",
            "Giới tính",
            "Tên phụ huynh",
            "Ghi chú",
            "Số xe",
            "Loại xe"
    };

    private static final String[] STUDENT_EXAMPLE = {
            "Nguyễn Văn An",
            "15/03/2015",
            "5A",
            "0912345678",
            "001234567890",
            "HS001",
            "Nam",
            "Nguyễn Thị Bình",
            "Dị ứng hải sản nhẹ",
            "Xe 01",
            "Xe 45 chỗ"
    };

    private static final String[] ACCOMPANYING_HEADERS = {
            "Họ tên",
            "Vai trò",
            "SĐT",
            "Lớp phụ trách",
            "Số xe"
    };

    private static final String[] ACCOMPANYING_EXAMPLE = {
            "Trần Văn Cường",
            "GVCN",
            "0987654321",
            "5A",
            "Xe 01"
    };

    public byte[] buildStudentRosterTemplate() {
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);

            Sheet students = workbook.createSheet("HocSinh");
            writeHeader(students, STUDENT_HEADERS, headerStyle);
            writeRow(students, 1, STUDENT_EXAMPLE);
            for (int i = 0; i < STUDENT_HEADERS.length; i++) {
                students.autoSizeColumn(i);
            }

            Sheet accompanying = workbook.createSheet("NguoiDiKem");
            writeHeader(accompanying, ACCOMPANYING_HEADERS, headerStyle);
            writeRow(accompanying, 1, ACCOMPANYING_EXAMPLE);
            for (int i = 0; i < ACCOMPANYING_HEADERS.length; i++) {
                accompanying.autoSizeColumn(i);
            }

            Sheet guide = workbook.createSheet("HuongDan");
            String[] notes = {
                    "Hướng dẫn điền file import danh sách học sinh VentourKids",
                    "1. Sheet HocSinh: bắt buộc có Họ tên, Ngày sinh, Lớp, SĐT phụ huynh, Mã định danh.",
                    "2. Ngày sinh dùng định dạng dd/MM/yyyy (ví dụ 15/03/2015).",
                    "3. Số xe / Loại xe (tuỳ chọn) giúp hệ thống tạo dòng xe và gán học sinh khi import.",
                    "4. Sheet NguoiDiKem (tuỳ chọn): Họ tên, Vai trò (PH/GVCN/HDV/...), SĐT.",
                    "5. Xoá dòng mẫu trước khi import dữ liệu thật (hoặc giữ và sửa thành dữ liệu thật).",
                    "6. Sau khi import có thể thêm/sửa/xoá từng học sinh trên web nếu danh sách chưa chốt."
            };
            for (int i = 0; i < notes.length; i++) {
                Row row = guide.createRow(i);
                row.createCell(0).setCellValue(notes[i]);
            }
            guide.autoSizeColumn(0);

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
