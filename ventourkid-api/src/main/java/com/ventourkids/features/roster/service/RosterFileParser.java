package com.ventourkids.features.roster.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.roster.dto.AccompanyingRow;
import com.ventourkids.features.roster.dto.ParsedRosterWorkbook;
import com.ventourkids.features.roster.dto.RosterErrorCode;
import com.ventourkids.features.roster.dto.RosterImportScope;
import com.ventourkids.features.roster.dto.RosterRow;
import com.ventourkids.features.roster.entity.AccompanyingParticipantRole;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Parses supported roster upload files into student or accompanying-adult rows
 * according to {@link RosterImportScope}.
 */
@Component
public class RosterFileParser {
    private static final int MAX_ROWS = 2_000;
    private final RosterTemplateValidator templateValidator;
    private final AccompanyingTemplateValidator accompanyingTemplateValidator;

    public RosterFileParser(RosterTemplateValidator templateValidator,
                            AccompanyingTemplateValidator accompanyingTemplateValidator) {
        this.templateValidator = templateValidator;
        this.accompanyingTemplateValidator = accompanyingTemplateValidator;
    }

    /**
     * Parses a roster upload for the students scope (default).
     */
    public ParsedRosterWorkbook parseWorkbookContent(MultipartFile file) {
        return parseWorkbookContent(file, RosterImportScope.STUDENTS);
    }

    /**
     * Parses a roster upload for the requested import scope only.
     */
    public ParsedRosterWorkbook parseWorkbookContent(MultipartFile file, RosterImportScope importScope) {
        // importScope không còn giới hạn nội dung trích ra nữa (2026-07-24, theo yêu cầu gộp 1 nút
        // import duy nhất) — luôn trích cả học sinh lẫn GV/PH tìm thấy trong 1 file. Tham số giữ
        // lại cho tương thích chữ ký gọi từ RosterImportService/log, không dùng để lọc bên trong.
        String filename = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
        try {
            if (filename.endsWith(".csv")) {
                return parseCsv(file);
            }
            return parseExcel(file);
        } catch (AppException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new AppException(RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name(),
                    "Roster file could not be parsed", HttpStatus.BAD_REQUEST);
        }
    }

    /**
     * @deprecated Prefer {@link #parseWorkbookContent(MultipartFile, RosterImportScope)}.
     */
    @Deprecated
    public List<RosterRow> parse(MultipartFile file) {
        return parseWorkbookContent(file, RosterImportScope.STUDENTS).students();
    }

    private ParsedRosterWorkbook parseExcel(MultipartFile file) throws Exception {
        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
            if (workbook.getNumberOfSheets() < 1) {
                throw new AppException(RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name(),
                        "Roster template has no sheets", HttpStatus.BAD_REQUEST);
            }

            List<RosterRow> students = new ArrayList<>();
            List<AccompanyingRow> accompanying = new ArrayList<>();
            boolean foundSheet = false;

            for (int sheetIndex = 0; sheetIndex < workbook.getNumberOfSheets(); sheetIndex++) {
                Sheet sheet = workbook.getSheetAt(sheetIndex);
                if (sheet == null || sheet.getLastRowNum() < 0) {
                    continue;
                }
                Row headerRow = sheet.getRow(0);
                List<String> headers = readHeader(headerRow);
                if (headers.isEmpty() || headers.stream().allMatch(String::isBlank)) {
                    continue;
                }

                String sheetName = sheet.getSheetName() == null ? "Sheet" + (sheetIndex + 1) : sheet.getSheetName();
                SheetKind kind = classifySheet(sheetName, headers);
                if (kind == SheetKind.ACCOMPANYING) {
                    accompanying.addAll(parseAccompanyingSheet(sheet, sheetName));
                    foundSheet = true;
                } else if (kind == SheetKind.STUDENTS) {
                    parseStudentSheetMixed(sheet, students, accompanying);
                    foundSheet = true;
                }
            }

            if (!foundSheet) {
                // Sheet đơn không đặt tên/không rõ kiểu — thử coi như sheet học sinh; sẽ tự báo
                // ROSTER_TEMPLATE_MISMATCH bên trong nếu header không khớp gì cả.
                parseStudentSheetMixed(workbook.getSheetAt(0), students, accompanying);
            }

            if (students.isEmpty() && accompanying.isEmpty()) {
                throw new AppException(RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name(),
                        "Roster template has no data rows", HttpStatus.BAD_REQUEST);
            }
            if (students.size() + accompanying.size() > MAX_ROWS) {
                throw new AppException(RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name(),
                        "Roster row limit exceeded", HttpStatus.BAD_REQUEST);
            }
            return new ParsedRosterWorkbook(students, accompanying);
        }
    }

    private SheetKind classifySheet(String sheetName, List<String> headers) {
        String normalizedName = normalizeSheetName(sheetName);
        if (isAccompanyingSheetName(normalizedName) || accompanyingTemplateValidator.looksLikeAccompanyingHeaders(headers)) {
            return SheetKind.ACCOMPANYING;
        }
        if (isStudentSheetName(normalizedName)) {
            return SheetKind.STUDENTS;
        }
        // Default first-pass: if headers look like students, treat as students.
        try {
            templateValidator.validateAndMap(headers);
            return SheetKind.STUDENTS;
        } catch (AppException ignored) {
            return SheetKind.UNKNOWN;
        }
    }

    private boolean isStudentSheetName(String normalized) {
        return normalized.contains("student")
                || normalized.contains("hocsinh")
                || normalized.contains("roster")
                || normalized.contains("danhsachhocsinh");
    }

    private boolean isAccompanyingSheetName(String normalized) {
        return normalized.contains("accompanying")
                || normalized.contains("adult")
                || normalized.contains("nguoilon")
                || normalized.contains("giaovien")
                || normalized.contains("phuhuynh")
                || normalized.contains("nguoildicung");
    }

    private String normalizeSheetName(String sheetName) {
        if (sheetName == null) {
            return "";
        }
        return Normalizer.normalize(sheetName.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replaceAll("[^A-Za-z0-9]", "")
                .toLowerCase(Locale.ROOT);
    }

    /**
     * Parses a sheet whose header matches the student template — nhưng KHÔNG giả định mọi dòng
     * đều là học sinh: dòng nào cột "Ngày sinh" đọc ra được vai trò (PH/GVCN/HDV/Y tế...) thay vì
     * ngày hợp lệ thì tách sang accompanying, đúng quy ước tài liệu trường gửi thật — 1 bảng gộp
     * chung học sinh + người lớn đi kèm, dùng luôn cột Ngày sinh để đánh dấu vai trò (2026-07-24,
     * xem roster_by_vehicle_mock.md — trước đó bảng gộp kiểu này không import được vào luồng nào).
     */
    private void parseStudentSheetMixed(Sheet sheet, List<RosterRow> students, List<AccompanyingRow> accompanying) {
        if (sheet == null || sheet.getLastRowNum() < 1) {
            throw new AppException(RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name(),
                    "Roster template has no data rows", HttpStatus.BAD_REQUEST);
        }
        Row header = sheet.getRow(0);
        Map<Integer, String> columns = templateValidator.validateAndMap(readHeader(header));
        String sheetName = sheet.getSheetName() == null ? "Sheet" : sheet.getSheetName();
        for (int rowIndex = 1; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
            Row row = sheet.getRow(rowIndex);
            if (row == null) {
                continue;
            }
            Map<String, String> values = readValues(row, columns);
            if (values.values().stream().allMatch(String::isBlank)) {
                continue;
            }
            if (students.size() + accompanying.size() >= MAX_ROWS) {
                throw new AppException(RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name(),
                        "Roster row limit exceeded", HttpStatus.BAD_REQUEST);
            }
            classifyStudentRow(values, rowIndex + 1, sheetName, students, accompanying);
        }
    }

    /**
     * Cột "Ngày sinh" (dateOfBirth) đọc ra được vai trò (PH/GVCN/HDV/Y tế...) → dòng người lớn đi
     * kèm, lấy tên/SĐT/lớp từ đúng cột tài liệu trường dùng cho người lớn (Họ và tên HS/SĐT phụ
     * huynh/Lớp thay vì Tên phụ huynh/Quan hệ với HS). Không parse được vai trò → dòng học sinh.
     */
    private void classifyStudentRow(Map<String, String> values, int rowNumber, String source,
            List<RosterRow> students, List<AccompanyingRow> accompanying) {
        AccompanyingParticipantRole role = accompanyingTemplateValidator.parseRole(values.get("dateOfBirth"));
        if (role != null) {
            accompanying.add(new AccompanyingRow(
                    rowNumber,
                    source,
                    values.getOrDefault("fullName", ""),
                    role,
                    values.getOrDefault("parentPhone", ""),
                    values.getOrDefault("className", "")));
            return;
        }
        students.add(toRosterRow(rowNumber, values));
    }

    private List<AccompanyingRow> parseAccompanyingSheet(Sheet sheet, String sheetName) {
        if (sheet == null || sheet.getLastRowNum() < 1) {
            return List.of();
        }
        Row header = sheet.getRow(0);
        Map<Integer, String> columns = accompanyingTemplateValidator.validateAndMap(readHeader(header));
        List<AccompanyingRow> rows = new ArrayList<>();
        for (int rowIndex = 1; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
            Row row = sheet.getRow(rowIndex);
            if (row == null) {
                continue;
            }
            Map<String, String> values = readValues(row, columns);
            if (values.values().stream().allMatch(String::isBlank)) {
                continue;
            }
            if (rows.size() >= MAX_ROWS) {
                throw new AppException(RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name(),
                        "Roster row limit exceeded", HttpStatus.BAD_REQUEST);
            }
            AccompanyingParticipantRole role = accompanyingTemplateValidator.parseRole(values.get("participantRole"));
            rows.add(new AccompanyingRow(
                    rowIndex + 1,
                    sheetName,
                    values.getOrDefault("fullName", ""),
                    role,
                    values.getOrDefault("phone", ""),
                    values.getOrDefault("assignedClassName", "")));
        }
        return rows;
    }

    private ParsedRosterWorkbook parseCsv(MultipartFile file) throws Exception {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
            String headerLine = reader.readLine();
            if (headerLine == null) {
                throw new AppException(RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name(),
                        "Roster template header is empty", HttpStatus.BAD_REQUEST);
            }
            List<String> header = splitCsvLine(headerLine);
            if (accompanyingTemplateValidator.looksLikeAccompanyingHeaders(header)) {
                return new ParsedRosterWorkbook(List.of(), parseAccompanyingCsv(reader, header));
            }
            List<RosterRow> students = new ArrayList<>();
            List<AccompanyingRow> accompanying = new ArrayList<>();
            parseStudentCsvMixed(reader, header, students, accompanying);
            if (students.isEmpty() && accompanying.isEmpty()) {
                throw new AppException(RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name(),
                        "Roster template has no data rows", HttpStatus.BAD_REQUEST);
            }
            return new ParsedRosterWorkbook(students, accompanying);
        }
    }

    /** CSV — cùng logic tách dòng theo cột Ngày sinh với {@link #parseStudentSheetMixed}. */
    private void parseStudentCsvMixed(BufferedReader reader, List<String> header, List<RosterRow> students,
            List<AccompanyingRow> accompanying) throws Exception {
        Map<Integer, String> columns = templateValidator.validateAndMap(header);
        String line;
        int rowNumber = 1;
        while ((line = reader.readLine()) != null) {
            rowNumber++;
            List<String> cells = splitCsvLine(line);
            Map<String, String> values = new HashMap<>();
            for (Map.Entry<Integer, String> entry : columns.entrySet()) {
                values.put(entry.getValue(), sanitize(entry.getKey() < cells.size() ? cells.get(entry.getKey()) : ""));
            }
            if (values.values().stream().allMatch(String::isBlank)) {
                continue;
            }
            if (students.size() + accompanying.size() >= MAX_ROWS) {
                throw new AppException(RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name(),
                        "Roster row limit exceeded", HttpStatus.BAD_REQUEST);
            }
            classifyStudentRow(values, rowNumber, "CSV", students, accompanying);
        }
    }

    private List<AccompanyingRow> parseAccompanyingCsv(BufferedReader reader, List<String> header) throws Exception {
        Map<Integer, String> columns = accompanyingTemplateValidator.validateAndMap(header);
        List<AccompanyingRow> rows = new ArrayList<>();
        String line;
        int rowNumber = 1;
        while ((line = reader.readLine()) != null) {
            rowNumber++;
            List<String> cells = splitCsvLine(line);
            Map<String, String> values = new HashMap<>();
            for (Map.Entry<Integer, String> entry : columns.entrySet()) {
                values.put(entry.getValue(), sanitize(entry.getKey() < cells.size() ? cells.get(entry.getKey()) : ""));
            }
            if (values.values().stream().allMatch(String::isBlank)) {
                continue;
            }
            if (rows.size() >= MAX_ROWS) {
                throw new AppException(RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name(),
                        "Roster row limit exceeded", HttpStatus.BAD_REQUEST);
            }
            AccompanyingParticipantRole role = accompanyingTemplateValidator.parseRole(values.get("participantRole"));
            rows.add(new AccompanyingRow(
                    rowNumber,
                    "CSV",
                    values.getOrDefault("fullName", ""),
                    role,
                    values.getOrDefault("phone", ""),
                    values.getOrDefault("assignedClassName", "")));
        }
        if (rows.isEmpty()) {
            throw new AppException(RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name(),
                    "Accompanying roster template has no data rows", HttpStatus.BAD_REQUEST);
        }
        return rows;
    }

    private List<String> readHeader(Row row) {
        if (row == null) {
            return List.of();
        }
        List<String> headers = new ArrayList<>();
        for (int i = 0; i < row.getLastCellNum(); i++) {
            headers.add(cellString(row.getCell(i)));
        }
        return headers;
    }

    private Map<String, String> readValues(Row row, Map<Integer, String> columns) {
        Map<String, String> values = new HashMap<>();
        for (Map.Entry<Integer, String> entry : columns.entrySet()) {
            values.put(entry.getValue(), sanitize(cellString(row.getCell(entry.getKey()))));
        }
        return values;
    }

    private String cellString(Cell cell) {
        if (cell == null) {
            return "";
        }
        if (cell.getCellType() == CellType.FORMULA) {
            throw new AppException(RosterErrorCode.ROSTER_UPLOAD_SECURITY_REJECTED.name(),
                    "Roster cell formulas are not allowed", HttpStatus.BAD_REQUEST);
        }
        if (cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
            LocalDate date = cell.getDateCellValue().toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
            return date.toString();
        }
        cell.setCellType(CellType.STRING);
        return cell.getStringCellValue();
    }

    private RosterRow toRosterRow(int rowNumber, Map<String, String> values) {
        return new RosterRow(
                rowNumber,
                values.getOrDefault("fullName", ""),
                values.getOrDefault("studentCode", ""),
                values.getOrDefault("identityNumber", ""),
                parseDate(values.get("dateOfBirth")),
                values.getOrDefault("gender", ""),
                values.getOrDefault("parentName", ""),
                values.getOrDefault("parentPhone", ""),
                values.getOrDefault("className", ""),
                values.getOrDefault("notes", ""),
                values.getOrDefault("foodAllergies", ""),
                values.getOrDefault("medicalSeverity", ""),
                values.getOrDefault("dietaryRestrictions", "")
        );
    }

    private LocalDate parseDate(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (Exception exception) {
            return LocalDate.MAX;
        }
    }

    private String sanitize(String value) {
        String sanitized = value == null ? "" : value.trim();
        if (!sanitized.isEmpty() && "=+-@".indexOf(sanitized.charAt(0)) >= 0) {
            throw new AppException(RosterErrorCode.ROSTER_UPLOAD_SECURITY_REJECTED.name(),
                    "Roster formula-like values are not allowed", HttpStatus.BAD_REQUEST);
        }
        return sanitized;
    }

    private List<String> splitCsvLine(String line) {
        return List.of(line.split(",", -1));
    }

    private enum SheetKind {
        STUDENTS,
        ACCOMPANYING,
        UNKNOWN
    }
}
