package com.ventourkids.features.roster.service;

import com.ventourkids.common.exception.AppException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RosterFileParserTest {
    private final RosterFileParser parser = new RosterFileParser(
            new RosterTemplateValidator(), new AccompanyingTemplateValidator());

    @Test
    void parsesCsvRosterRows() {
        MockMultipartFile file = csv("""
                fullName,parentPhone,dateOfBirth,className,identityNumber,studentCode,gender
                Student One,0901234567,2015-01-01,6A1,,S001,Nam
                """);

        assertThat(parser.parse(file)).hasSize(1);
    }

    @Test
    void rejectsFormulaInjectionValues() {
        MockMultipartFile file = csv("""
                fullName,parentPhone,dateOfBirth,className,identityNumber,studentCode,gender
                =cmd,0901234567,2015-01-01,6A1,,S001,Nam
                """);

        assertThatThrownBy(() -> parser.parse(file)).isInstanceOf(AppException.class);
    }

    @Test
    void rejectsHeaderMismatch() {
        MockMultipartFile file = csv("""
                unexpected,columns
                Student,6A1
                """);

        assertThatThrownBy(() -> parser.parse(file)).isInstanceOf(AppException.class);
    }

    private MockMultipartFile csv(String content) {
        return new MockMultipartFile("file", "roster.csv", "text/csv", content.getBytes(StandardCharsets.UTF_8));
    }
}
