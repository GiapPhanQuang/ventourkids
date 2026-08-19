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
import org.apache.poi.ss.usermodel.DataFormatter;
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
    private static final DataFormatter CELL_FORMATTER = new DataFormatter(Locale.ROOT);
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
     * Parses a roster upload for the requested import scope.
     * <ul>
     *   <li>{@link RosterImportScope#STUDENTS} — học sinh + PH/GV trong file danh sách (bỏ sheet phân xe)</li>
     *   <li>{@link RosterImportScope#ACCOMPANYING} — sheet/file người lớn đi kèm</li>
     *   <li>{@link RosterImportScope#VEHICLE_ASSIGNMENT} — chỉ sheet/file lớp → xe</li>
     * </ul>
     */
    public ParsedRosterWorkbook parseWorkbookContent(MultipartFile file, RosterImportScope importScope) {
        RosterImportScope scope = importScope == null ? RosterImportScope.STUDENTS : importScope;
        String filename = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
        try {
            if (filename.endsWith(".csv")) {
                return parseCsv(file, scope);
            }
            return parseExcel(file, scope);
        } catch (AppException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new AppException(RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name(),
                    "Không thể đọc dữ liệu file", HttpStatus.BAD_REQUEST);
        }
    }

    /**
     * @deprecated Prefer {@link #parseWorkbookContent(MultipartFile, RosterImportScope)}.
     */
    @Deprecated
    public List<RosterRow> parse(MultipartFile file) {
        return parseWorkbookContent(file, RosterImportScope.STUDENTS).students();
    }

    private ParsedRosterWorkbook parseExcel(MultipartFile file, RosterImportScope scope) throws Exception {
        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
            if (workbook.getNumberOfSheets() < 1) {
                throw new AppException(RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name(),
                        "File danh sách học sinh không có dữ liệu (không có sheet)", HttpStatus.BAD_REQUEST);
            }

            List<RosterRow> students = new ArrayList<>();
            List<AccompanyingRow> accompanying = new ArrayList<>();
            List<ParsedRosterWorkbook.ClassVehicleMapRow> classMaps = new ArrayList<>();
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
                if (kind == SheetKind.CLASS_VEHICLE_MAP) {
                    if (scope != RosterImportScope.VEHICLE_ASSIGNMENT && scope != RosterImportScope.STUDENTS) {
                        continue;
                    }
                    // STUDENTS import ignores vehicle-map sheets (import phân xe riêng).
                    if (scope == RosterImportScope.VEHICLE_ASSIGNMENT) {
                        classMaps.addAll(parseClassVehicleMapSheet(sheet));
                        foundSheet = true;
                    }
                } else if (kind == SheetKind.ACCOMPANYING) {
                    if (scope == RosterImportScope.VEHICLE_ASSIGNMENT) {
                        continue;
                    }
                    accompanying.addAll(parseAccompanyingSheet(sheet, sheetName));
                    foundSheet = true;
                } else if (kind == SheetKind.STUDENTS) {
                    if (scope == RosterImportScope.VEHICLE_ASSIGNMENT) {
                        continue;
                    }
                    parseStudentSheetMixed(sheet, students, accompanying);
                    foundSheet = true;
                }
            }

            if (!foundSheet) {
                if (scope == RosterImportScope.VEHICLE_ASSIGNMENT) {
                    throw new AppException(RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name(),
                            "Không tìm thấy mẫu phân xe (cần có sheet chứa cột Lớp và Số xe)", HttpStatus.BAD_REQUEST);
                }
                // Sheet đơn không đặt tên/không rõ kiểu — thử coi như sheet học sinh.
                parseStudentSheetMixed(workbook.getSheetAt(0), students, accompanying);
            }

            if (scope == RosterImportScope.VEHICLE_ASSIGNMENT) {
                if (classMaps.isEmpty()) {
                    throw new AppException(RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name(),
                            "File phân xe không có dữ liệu", HttpStatus.BAD_REQUEST);
                }
                return new ParsedRosterWorkbook(List.of(), List.of(), classMaps);
            }

            if (students.isEmpty() && accompanying.isEmpty()) {
                throw new AppException(RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name(),
                        "File danh sách học sinh không có dữ liệu", HttpStatus.BAD_REQUEST);
            }
            if (students.size() + accompanying.size() > MAX_ROWS) {
                throw new AppException(RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name(),
                        "File danh sách vượt quá giới hạn số lượng dữ liệu", HttpStatus.BAD_REQUEST);
            }
            return new ParsedRosterWorkbook(students, accompanying, List.of());
        }
    }

    private SheetKind classifySheet(String sheetName, List<String> headers) {
        String normalizedName = normalizeSheetName(sheetName);
        if (isClassVehicleMapSheet(normalizedName, headers)) {
            return SheetKind.CLASS_VEHICLE_MAP;
        }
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

    private boolean isClassVehicleMapSheet(String normalizedName, List<String> headers) {
        if (normalizedName.contains("phancongxe")
                || normalizedName.contains("phancong")
                || normalizedName.contains("vehicleassign")
                || normalizedName.contains("busassign")) {
            return true;
        }
        Map<Integer, String> mapped = templateValidator.mapKnownHeaders(headers);
        return mapped.containsValue("className")
                && mapped.containsValue("vehicleLabel")
                && !mapped.containsValue("fullName");
    }

    private List<ParsedRosterWorkbook.ClassVehicleMapRow> parseClassVehicleMapSheet(Sheet sheet) {
        if (sheet == null || sheet.getLastRowNum() < 1) {
            return List.of();
        }
        Map<Integer, String> columns = templateValidator.mapKnownHeaders(readHeader(sheet.getRow(0)));
        List<ParsedRosterWorkbook.ClassVehicleMapRow> rows = new ArrayList<>();
        for (int rowIndex = 1; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
            Row row = sheet.getRow(rowIndex);
            if (row == null) {
                continue;
            }
            Map<String, String> values = readValues(row, columns);
            String classes = values.getOrDefault("className", "").trim();
            String vehicle = values.getOrDefault("vehicleLabel", "").trim();
            if (classes.isBlank() || vehicle.isBlank()) {
                continue;
            }
            rows.add(new ParsedRosterWorkbook.ClassVehicleMapRow(
                    classes, vehicle, blankToNull(values.get("vehicleType"))));
        }
        return rows;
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
                    "File danh sách học sinh không có dữ liệu", HttpStatus.BAD_REQUEST);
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
                        "File danh sách vượt quá giới hạn số lượng dữ liệu", HttpStatus.BAD_REQUEST);
            }
            classifyStudentRow(values, rowIndex + 1, sheetName, students, accompanying);
        }
    }

    /**
     * Cột "Ngày sinh" parse được vai trò (PH/GVCN/HDV/Y tế...) → dòng người lớn đi kèm.
     * Tên / SĐT / Email liên hệ / Lớp trên cùng hàng ghi thẳng vào accompanying
     * (không join sang HS). Không parse được vai trò → dòng học sinh.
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
                    blankToNull(values.get("parentEmail")),
                    values.getOrDefault("className", ""),
                    blankToNull(values.get("vehicleLabel"))));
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
                        "File danh sách vượt quá giới hạn số lượng dữ liệu", HttpStatus.BAD_REQUEST);
            }
            AccompanyingParticipantRole role = accompanyingTemplateValidator.parseRole(values.get("participantRole"));
            rows.add(new AccompanyingRow(
                    rowIndex + 1,
                    sheetName,
                    values.getOrDefault("fullName", ""),
                    role,
                    values.getOrDefault("phone", ""),
                    blankToNull(values.get("email")),
                    values.getOrDefault("assignedClassName", ""),
                    blankToNull(values.get("vehicleLabel"))));
        }
        return rows;
    }

    private ParsedRosterWorkbook parseCsv(MultipartFile file, RosterImportScope scope) throws Exception {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
            String headerLine = reader.readLine();
            if (headerLine == null) {
                throw new AppException(RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name(),
                        "Tiêu đề của file danh sách học sinh bị trống", HttpStatus.BAD_REQUEST);
            }
            List<String> header = splitCsvLine(headerLine);
            if (isClassVehicleMapSheet("", header)) {
                if (scope != RosterImportScope.VEHICLE_ASSIGNMENT) {
                    throw new AppException(RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name(),
                            "File phân xe phải import ở tab Xe (không import chung với danh sách học sinh)",
                            HttpStatus.BAD_REQUEST);
                }
                List<ParsedRosterWorkbook.ClassVehicleMapRow> classMaps = parseClassVehicleMapCsv(reader, header);
                if (classMaps.isEmpty()) {
                    throw new AppException(RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name(),
                            "File phân xe không có dữ liệu", HttpStatus.BAD_REQUEST);
                }
                return new ParsedRosterWorkbook(List.of(), List.of(), classMaps);
            }
            if (scope == RosterImportScope.VEHICLE_ASSIGNMENT) {
                throw new AppException(RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name(),
                        "Không tìm thấy mẫu phân xe (cần cột Lớp, Số xe)", HttpStatus.BAD_REQUEST);
            }
            if (accompanyingTemplateValidator.looksLikeAccompanyingHeaders(header)) {
                return new ParsedRosterWorkbook(List.of(), parseAccompanyingCsv(reader, header));
            }
            List<RosterRow> students = new ArrayList<>();
            List<AccompanyingRow> accompanying = new ArrayList<>();
            parseStudentCsvMixed(reader, header, students, accompanying);
            if (students.isEmpty() && accompanying.isEmpty()) {
                throw new AppException(RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name(),
                        "File danh sách học sinh không có dữ liệu", HttpStatus.BAD_REQUEST);
            }
            return new ParsedRosterWorkbook(students, accompanying);
        }
    }

    private List<ParsedRosterWorkbook.ClassVehicleMapRow> parseClassVehicleMapCsv(
            BufferedReader reader, List<String> header) throws Exception {
        Map<Integer, String> columns = templateValidator.mapKnownHeaders(header);
        List<ParsedRosterWorkbook.ClassVehicleMapRow> rows = new ArrayList<>();
        String line;
        while ((line = reader.readLine()) != null) {
            List<String> cells = splitCsvLine(line);
            Map<String, String> values = new HashMap<>();
            for (Map.Entry<Integer, String> entry : columns.entrySet()) {
                values.put(entry.getValue(), sanitize(entry.getKey() < cells.size() ? cells.get(entry.getKey()) : ""));
            }
            String classes = values.getOrDefault("className", "").trim();
            String vehicle = values.getOrDefault("vehicleLabel", "").trim();
            if (classes.isBlank() || vehicle.isBlank()) {
                continue;
            }
            rows.add(new ParsedRosterWorkbook.ClassVehicleMapRow(
                    classes, vehicle, blankToNull(values.get("vehicleType"))));
        }
        return rows;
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
                        "File danh sách vượt quá giới hạn số lượng dữ liệu", HttpStatus.BAD_REQUEST);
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
                        "File danh sách vượt quá giới hạn số lượng dữ liệu", HttpStatus.BAD_REQUEST);
            }
            AccompanyingParticipantRole role = accompanyingTemplateValidator.parseRole(values.get("participantRole"));
            rows.add(new AccompanyingRow(
                    rowNumber,
                    "CSV",
                    values.getOrDefault("fullName", ""),
                    role,
                    values.getOrDefault("phone", ""),
                    blankToNull(values.get("email")),
                    values.getOrDefault("assignedClassName", ""),
                    blankToNull(values.get("vehicleLabel"))));
        }
        if (rows.isEmpty()) {
            throw new AppException(RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name(),
                    "Danh sách người đi kèm không có dữ liệu", HttpStatus.BAD_REQUEST);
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
                    "Không hỗ trợ ô chứa công thức", HttpStatus.BAD_REQUEST);
        }
        if (cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
            LocalDate date = cell.getDateCellValue().toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
            return date.toString();
        }
        // POI 5.x: setCellType(STRING) on an already-STRING cell clears its value — format in place.
        return CELL_FORMATTER.formatCellValue(cell);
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
                normalizeParentEmail(values.get("parentEmail")),
                values.getOrDefault("className", ""),
                values.getOrDefault("notes", ""),
                values.getOrDefault("foodAllergies", ""),
                values.getOrDefault("medicalSeverity", ""),
                values.getOrDefault("dietaryRestrictions", ""),
                blankToNull(values.get("vehicleLabel")),
                blankToNull(values.get("vehicleType"))
        );
    }

    private LocalDate parseDate(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        try {
            return LocalDate.parse(trimmed);
        } catch (Exception ignored) {
            // fall through to school formats
        }
        for (java.time.format.DateTimeFormatter formatter : List.of(
                java.time.format.DateTimeFormatter.ofPattern("d/M/yyyy"),
                java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"),
                java.time.format.DateTimeFormatter.ofPattern("d-M-yyyy"),
                java.time.format.DateTimeFormatter.ofPattern("dd-MM-yyyy"))) {
            try {
                return LocalDate.parse(trimmed, formatter);
            } catch (Exception ignored) {
                // try next
            }
        }
        return LocalDate.MAX;
    }

    private String normalizeParentEmail(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim().toLowerCase(Locale.ROOT);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private String sanitize(String value) {
        String sanitized = value == null ? "" : value.trim();
        if (!sanitized.isEmpty() && "=+-@".indexOf(sanitized.charAt(0)) >= 0) {
            throw new AppException(RosterErrorCode.ROSTER_UPLOAD_SECURITY_REJECTED.name(),
                    "Không hỗ trợ dữ liệu bắt đầu bằng dấu =, +, -, @", HttpStatus.BAD_REQUEST);
        }
        return sanitized;
    }

    private List<String> splitCsvLine(String line) {
        return List.of(line.split(",", -1));
    }

    private enum SheetKind {
        STUDENTS,
        ACCOMPANYING,
        CLASS_VEHICLE_MAP,
        UNKNOWN
    }
}
