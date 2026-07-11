package com.ventourkids.features.roster.service;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

public class RosterExcelTestGenerator {

    @Test
    public void generateAllTestExcelFiles() throws IOException {
        String outputDir = "C:/Capstone2026/su26-sep490_g70/05-Development/roster-test-excel-files";
        File dir = new File(outputDir);
        if (!dir.exists()) {
            dir.mkdirs();
        }

        // 1. Success 100%
        generateExcel(dir, "01_roster_success_100_percent.xlsx", new String[][]{
                {"fullName", "className", "dateOfBirth", "parentPhone", "identityNumber", "studentCode", "gender", "notes"},
                {"Nguyễn Văn An", "6A1", "2015-05-10", "0901234567", "", "HS001", "Nam", "Học sinh ngoan"},
                {"Trần Thị Bình", "6A1", "2015-08-15", "0907654321", "", "HS002", "Nữ", "Dị ứng hải sản"},
                {"Lê Hoàng Cường", "6A2", "2015-03-20", "0912345678", "", "HS003", "Nam", ""},
                {"Phạm Mai Dung", "6A2", "2015-11-01", "0987654321", "", "HS004", "Nữ", ""},
                {"Vũ Minh Đức", "6A2", "2015-12-12", "0934567890", "", "HS005", "Nam", "Ăn chay"}
        });

        // 2. Partial Success
        generateExcel(dir, "02_roster_partial_success.xlsx", new String[][]{
                {"fullName", "className", "dateOfBirth", "parentPhone", "identityNumber", "studentCode", "gender"},
                {"Nguyễn Văn An", "6A1", "2015-05-10", "0901234567", "", "HS001", "Nam"},
                {"", "6A1", "2015-05-10", "0901234568", "", "HS002", ""},
                {"Trần Thị Bình", "6A1", "2015-08-15", "sdt_sai_123", "", "HS003", "Nữ"},
                {"Lê Hoàng Cường", "6A2", "2030-01-01", "0903333333", "", "HS004", "Nam"},
                {"Phạm Mai Dung", "6A2", "2015-11-20", "0904444444", "", "HS005", "Nữ"}
        });

        // 3. Failed All Invalid
        generateExcel(dir, "03_roster_failed_all_invalid.xlsx", new String[][]{
                {"fullName", "className", "dateOfBirth", "parentPhone", "identityNumber", "studentCode", "gender"},
                {"", "6A1", "2015-05-10", "0901234567", "", "", ""},
                {"Trần Thị Bình", "", "2015-08-15", "0907654321", "", "", ""},
                {"Lê Hoàng Cường", "6A1", "2015-03-20", "sdt_khong_hop_le", "", "", ""}
        });

        // 4. Failed Formula Injection
        generateExcelWithFormula(dir, "04_roster_failed_formula_injection.xlsx");

        // 5. Failed Header Mismatch
        generateExcel(dir, "05_roster_failed_header_mismatch.xlsx", new String[][]{
                {"TenHocSinh_KhongDung", "LopHoc_KhongDung", "NgaySinh_KhongDung", "SDT_KhongDung"},
                {"Nguyễn Văn An", "6A1", "2015-05-10", "0901234567"}
        });

        // 6. Duplicate in File
        generateExcel(dir, "06_roster_duplicate_in_file.xlsx", new String[][]{
                {"fullName", "className", "dateOfBirth", "parentPhone", "identityNumber", "studentCode", "gender"},
                {"Nguyễn Văn An", "6A1", "2015-05-10", "0901234567", "", "HS001", "Nam"},
                {"Nguyễn Văn An", "6A1", "2015-05-10", "0901234567", "", "HS001", "Nam"}
        });

        // 7. Vietnamese Header Success
        generateExcel(dir, "07_roster_vietnamese_header_success.xlsx", new String[][]{
                {"họ tên", "lớp", "ngày sinh", "sđt phụ huynh", "mã định danh", "mã học sinh", "giới tính", "ghi chú"},
                {"Hoàng Ngọc Bách", "7A1", "2014-02-14", "0911223344", "", "VN001", "Nam", "Ăn bán trú"},
                {"Đặng Thùy Chi", "7A1", "2014-09-09", "0955667788", "", "VN002", "Nữ", "Đón muộn"}
        });

        System.out.println("All 7 test Excel files generated successfully in " + outputDir);
    }

    @Test
    public void generateLargeSuccessRoster1000Rows() throws IOException {
        String outputDir = "C:/Capstone2026/su26-sep490_g70/05-Development/roster-test-excel-files";
        File dir = new File(outputDir);
        if (!dir.exists()) {
            dir.mkdirs();
        }

        String[][] data = new String[1001][8];
        data[0] = new String[]{"fullName", "className", "dateOfBirth", "parentPhone", "identityNumber", "studentCode", "gender", "notes"};
        for (int i = 1; i <= 1000; i++) {
            int day = ((i - 1) % 28) + 1;
            int month = ((i - 1) % 12) + 1;
            String suffix = String.format("%04d", i);
            data[i] = new String[]{
                    "Test Student " + suffix,
                    "6A" + (((i - 1) % 10) + 1),
                    String.format("2015-%02d-%02d", month, day),
                    "09" + String.format("%08d", i),
                    "",
                    "LOAD" + suffix,
                    i % 2 == 0 ? "Nu" : "Nam",
                    "Load test row " + suffix
            };
        }

        generateExcel(dir, "19_roster_success_1000_rows.xlsx", data);
        System.out.println("Generated 19_roster_success_1000_rows.xlsx with 1000 data rows in " + outputDir);
    }

    private void generateExcel(File dir, String filename, String[][] data) throws IOException {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("StudentRoster");
            for (int r = 0; r < data.length; r++) {
                Row row = sheet.createRow(r);
                for (int c = 0; c < data[r].length; c++) {
                    Cell cell = row.createCell(c);
                    cell.setCellValue(data[r][c]);
                }
            }
            try (FileOutputStream fos = new FileOutputStream(new File(dir, filename))) {
                workbook.write(fos);
            }
        }
    }

    private void generateExcelWithFormula(File dir, String filename) throws IOException {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("StudentRoster");
            Row header = sheet.createRow(0);
            String[] headers = {"fullName", "className", "dateOfBirth", "parentPhone", "identityNumber", "studentCode", "gender"};
            for (int c = 0; c < headers.length; c++) {
                header.createCell(c).setCellValue(headers[c]);
            }
            Row row = sheet.createRow(1);
            Cell formulaCell = row.createCell(0);
            formulaCell.setCellFormula("CONCATENATE(\"Nguyễn \", \"Văn An\")");
            row.createCell(1).setCellValue("6A1");
            row.createCell(2).setCellValue("2015-05-10");
            row.createCell(3).setCellValue("0901234567");
            row.createCell(4).setCellValue("");
            row.createCell(5).setCellValue("HS001");
            row.createCell(6).setCellValue("Nam");

            try (FileOutputStream fos = new FileOutputStream(new File(dir, filename))) {
                workbook.write(fos);
            }
        }
    }
}
