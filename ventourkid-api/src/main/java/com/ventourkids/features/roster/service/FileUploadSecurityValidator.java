package com.ventourkids.features.roster.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.roster.dto.RosterErrorCode;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.util.Locale;
import java.util.Set;

/**
 * Validates roster upload metadata before parsing any file content.
 */
@Component
public class FileUploadSecurityValidator {
    private static final long MAX_BYTES = 50L * 1024L * 1024L;
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(".xlsx", ".xls", ".csv");
    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/vnd.ms-excel",
            "text/csv",
            "application/csv",
            "application/octet-stream");

    /**
     * Rejects unsupported, empty, oversized, and macro-enabled files.
     *
     * @param file uploaded file
     */
    public void validate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw badRequest(RosterErrorCode.ROSTER_TEMPLATE_MISMATCH, "File danh sách không được để trống");
        }
        String filename = safeFilename(file.getOriginalFilename()).toLowerCase(Locale.ROOT);
        if (file.getSize() > MAX_BYTES) {
            throw new AppException(RosterErrorCode.ROSTER_FILE_SIZE_EXCEEDED.name(),
                    "Kích thước file vượt quá giới hạn 50MB", HttpStatus.PAYLOAD_TOO_LARGE);
        }
        if (filename.endsWith(".xlsm")) {
            throw badRequest(RosterErrorCode.ROSTER_UPLOAD_SECURITY_REJECTED, "Định dạng file không được hỗ trợ");
        }
        boolean allowed = ALLOWED_EXTENSIONS.stream().anyMatch(filename::endsWith);
        if (!allowed) {
            throw badRequest(RosterErrorCode.ROSTER_INVALID_FILE_FORMAT, "Định dạng file không được hỗ trợ");
        }
        String contentType = file.getContentType();
        if (contentType != null && !contentType.isBlank() && !ALLOWED_CONTENT_TYPES.contains(contentType)) {
            throw badRequest(RosterErrorCode.ROSTER_INVALID_FILE_FORMAT, "Định dạng file không được hỗ trợ");
        }
    }

    /**
     * Returns a safe filename without path components.
     *
     * @param originalFilename original upload filename
     * @return sanitized filename
     */
    public String safeFilename(String originalFilename) {
        if (originalFilename == null || originalFilename.isBlank()) {
            return "roster-upload";
        }
        return originalFilename.replace("\\", "/").substring(originalFilename.replace("\\", "/").lastIndexOf('/') + 1);
    }

    private AppException badRequest(RosterErrorCode code, String message) {
        return new AppException(code.name(), message, HttpStatus.BAD_REQUEST);
    }
}
