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

    private ParsedRosterWorkbook parseExcel(MultipartFile file, RosterImportScope scope) throws Exception {
        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
            if (workbook.getNumberOfSheets() < 1) {
                throw new AppException(RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name(),
                        "Roster template has no sheets", HttpStatus.BAD_REQUEST);
            }

            List<RosterRow> students = new ArrayList<>();
            List<AccompanyingRow> accompanying = new ArrayList<>();
            boolean foundStudentSheet = false;
            boolean foundAccompanyingSheet = false;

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
                if (kind == SheetKind.ACCOMPANYING && scope == RosterImportScope.ACCOMPANYING) {
                    accompanying.addAll(parseAccompanyingSheet(sheet, sheetName));
                    foundAccompanyingSheet = true;
                } else if (kind == SheetKind.STUDENTS && scope == RosterImportScope.STUDENTS) {
                    students.addAll(parseStudentSheet(sheet));
                    foundStudentSheet = true;
                }
            }

            if (scope == RosterImportScope.STUDENTS && !foundStudentSheet && students.isEmpty()) {
                Sheet first = workbook.getSheetAt(0);
                students = parseStudentSheet(first);
            }
            if (scope == RosterImportScope.ACCOMPANYING && !foundAccompanyingSheet && accompanying.isEmpty()) {
                Sheet first = workbook.getSheetAt(0);
                String sheetName = first.getSheetName() == null ? "Accompanying" : first.getSheetName();
                accompanying = parseAccompanyingSheet(first, sheetName);
            }

            if (scope == RosterImportScope.STUDENTS && students.isEmpty()) {
                throw new AppException(RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name(),
                        "Student roster template has no data rows", HttpStatus.BAD_REQUEST);
            }
            if (scope == RosterImportScope.ACCOMPANYING && accompanying.isEmpty()) {
                throw new AppException(RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name(),
                        "Accompanying roster template has no data rows", HttpStatus.BAD_REQUEST);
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

    private List<RosterRow> parseStudentSheet(Sheet sheet) {
        if (sheet == null || sheet.getLastRowNum() < 1) {
            throw new AppException(RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name(),
                    "Roster template has no data rows", HttpStatus.BAD_REQUEST);
        }
        Row header = sheet.getRow(0);
        Map<Integer, String> columns = templateValidator.validateAndMap(readHeader(header));
        List<RosterRow> rows = new ArrayList<>();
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
            rows.add(toRosterRow(rowIndex + 1, values));
        }
        if (rows.isEmpty()) {
            throw new AppException(RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name(),
                    "Roster template has no data rows", HttpStatus.BAD_REQUEST);
        }
        return rows;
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

    private ParsedRosterWorkbook parseCsv(MultipartFile file, RosterImportScope scope) throws Exception {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
            String headerLine = reader.readLine();
            if (headerLine == null) {
                throw new AppException(RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name(),
                        "Roster template header is empty", HttpStatus.BAD_REQUEST);
            }
            List<String> header = splitCsvLine(headerLine);
            if (scope == RosterImportScope.ACCOMPANYING) {
                return new ParsedRosterWorkbook(List.of(), parseAccompanyingCsv(reader, header));
            }
            return new ParsedRosterWorkbook(parseStudentCsv(reader, header), List.of());
        }
    }

    private List<RosterRow> parseStudentCsv(BufferedReader reader, List<String> header) throws Exception {
        Map<Integer, String> columns = templateValidator.validateAndMap(header);
        List<RosterRow> rows = new ArrayList<>();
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
            rows.add(toRosterRow(rowNumber, values));
        }
        if (rows.isEmpty()) {
            throw new AppException(RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name(),
                    "Student roster template has no data rows", HttpStatus.BAD_REQUEST);
        }
        return rows;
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
                values.getOrDefault("notes", "")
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
