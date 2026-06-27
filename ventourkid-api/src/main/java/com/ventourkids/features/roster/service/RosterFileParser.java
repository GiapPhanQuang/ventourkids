package com.ventourkids.features.roster.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.roster.dto.RosterErrorCode;
import com.ventourkids.features.roster.dto.RosterRow;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Parses supported roster upload files into sanitized rows.
 */
@Component
public class RosterFileParser {
    private static final int MAX_ROWS = 2_000;
    private final RosterTemplateValidator templateValidator;

    /**
     * Creates a parser using the shared template validator.
     *
     * @param templateValidator template validator
     */
    public RosterFileParser(RosterTemplateValidator templateValidator) {
        this.templateValidator = templateValidator;
    }

    /**
     * Parses a roster upload.
     *
     * @param file uploaded spreadsheet or CSV
     * @return parsed rows
     */
    public List<RosterRow> parse(MultipartFile file) {
        String filename = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
        try {
            if (filename.endsWith(".csv")) {
                return parseCsv(file);
            }
            return parseWorkbook(file);
        } catch (AppException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new AppException(RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name(),
                    "Roster file could not be parsed", HttpStatus.BAD_REQUEST);
        }
    }

    private List<RosterRow> parseWorkbook(MultipartFile file) throws Exception {
        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
            org.apache.poi.ss.usermodel.Sheet sheet = workbook.getSheetAt(0);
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
    }

    private List<RosterRow> parseCsv(MultipartFile file) throws Exception {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
            String headerLine = reader.readLine();
            if (headerLine == null) {
                throw new AppException(RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name(),
                        "Roster template header is empty", HttpStatus.BAD_REQUEST);
            }
            List<String> header = splitCsvLine(headerLine);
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
                        "Roster template has no data rows", HttpStatus.BAD_REQUEST);
            }
            return rows;
        }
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
}
