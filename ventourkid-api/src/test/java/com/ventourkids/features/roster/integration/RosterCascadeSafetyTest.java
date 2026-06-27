package com.ventourkids.features.roster.integration;

import com.ventourkids.features.roster.entity.BookingRosterStudent;
import jakarta.persistence.CascadeType;
import jakarta.persistence.ManyToOne;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class RosterCascadeSafetyTest {

    @Test
    void bookingRosterStudent_DoesNotCascadeDelete_ToMasterData() {
        for (Field field : BookingRosterStudent.class.getDeclaredFields()) {
            if (field.isAnnotationPresent(ManyToOne.class)) {
                ManyToOne annotation = field.getAnnotation(ManyToOne.class);
                CascadeType[] cascades = annotation.cascade();
                
                // Ensure REMOVE or ALL is not in cascade types
                assertThat(Arrays.asList(cascades))
                        .doesNotContain(CascadeType.REMOVE)
                        .doesNotContain(CascadeType.ALL);
            }
        }
    }
}
