package com.ventourkids.features.roster.integration;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.roster.service.AccompanyingTemplateValidator;
import com.ventourkids.features.roster.service.RosterFileParser;
import com.ventourkids.features.roster.service.RosterTemplateValidator;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RosterParserPerformanceTest {

    private final RosterTemplateValidator validator = new RosterTemplateValidator();
    private final RosterFileParser parser = new RosterFileParser(validator, new AccompanyingTemplateValidator());

    @Test
    void parse_1500RowsCsv_SuccessfullyAndQuickly() {
        StringBuilder csv = new StringBuilder("fullName,parentPhone,dateOfBirth,className,identityNumber,studentCode,gender,parentEmail\n");
        for (int i = 0; i < 1500; i++) {
            csv.append("Student").append(i).append(",0901234567,2015-01-01,ClassA,,S")
                    .append(i).append(",Nam,parent@example.com\n");
        }
        
        MockMultipartFile file = new MockMultipartFile("file", "test.csv", "text/csv", csv.toString().getBytes(StandardCharsets.UTF_8));
        
        long start = System.currentTimeMillis();
        var result = parser.parse(file);
        long duration = System.currentTimeMillis() - start;

        assertThat(result).hasSize(1500);
        // Should parse under 1 second (1000ms) typically
        assertThat(duration).isLessThan(2000);
    }

    @Test
    void parse_ExceedsMaxRows_ThrowsException() {
        StringBuilder csv = new StringBuilder("fullName,parentPhone,dateOfBirth,className,identityNumber,studentCode,gender,parentEmail\n");
        for (int i = 0; i < 2001; i++) {
            csv.append("Student").append(i).append(",0901234567,2015-01-01,ClassA,,S")
                    .append(i).append(",Nam,parent@example.com\n");
        }

        String content = csv.toString();

        assertThatThrownBy(() -> parser.parse(new MockMultipartFile("file", "file.csv", "text/csv", content.getBytes())))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("vượt quá giới hạn");
    }
}
