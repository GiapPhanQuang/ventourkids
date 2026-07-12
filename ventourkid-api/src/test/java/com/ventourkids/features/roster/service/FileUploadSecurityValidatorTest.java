package com.ventourkids.features.roster.service;

import com.ventourkids.common.exception.AppException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FileUploadSecurityValidatorTest {
    private final FileUploadSecurityValidator validator = new FileUploadSecurityValidator();

    @Test
    void acceptsSupportedXlsxFile() {
        MockMultipartFile file = new MockMultipartFile("file", "roster.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", new byte[]{1, 2});

        assertThatCode(() -> validator.validate(file)).doesNotThrowAnyException();
    }

    @Test
    void rejectsMacroEnabledFile() {
        MockMultipartFile file = new MockMultipartFile("file", "roster.xlsm",
                "application/vnd.ms-excel.sheet.macroEnabled.12", new byte[]{1, 2});

        assertThatThrownBy(() -> validator.validate(file)).isInstanceOf(AppException.class);
    }

    @Test
    void rejectsFilesLargerThan50Mb() {
        MockMultipartFile file = new MockMultipartFile("file", "roster.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", new byte[(50 * 1024 * 1024) + 1]);

        assertThatThrownBy(() -> validator.validate(file)).isInstanceOf(AppException.class);
    }

    @Test
    void rejectsEmptyFile() {
        MockMultipartFile file = new MockMultipartFile("file", "roster.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", new byte[0]);

        assertThatThrownBy(() -> validator.validate(file)).isInstanceOf(AppException.class);
    }
}
