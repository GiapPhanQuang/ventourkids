package com.ventourkids.features.roster.integration;

import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.service.AesStringConverter;
import jakarta.persistence.Convert;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RosterEncryptionIntegrationTest {
    @Test
    void bookingRosterPiiFields_AreEncrypted() {
        assertThat(BookingRosterStudent.class.getDeclaredFields())
                .filteredOn(field -> field.getName().endsWith("Encrypted"))
                .allMatch(field -> {
                    Convert convert = field.getAnnotation(Convert.class);
                    return convert != null && convert.converter().equals(AesStringConverter.class);
                });
    }
}
