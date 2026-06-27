package com.ventourkids.features.roster.integration;

import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.entity.RosterImportBatch;
import com.ventourkids.features.roster.entity.SchoolClass;
import com.ventourkids.features.roster.entity.Student;
import com.ventourkids.features.roster.entity.StudentClassMembership;
import jakarta.persistence.FetchType;
import jakarta.persistence.ManyToOne;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.assertj.core.api.Assertions.assertThat;

class RosterJpaMappingTest {

    @Test
    void bookingRosterStudent_ManyToOne_UsesLazyFetch() {
        for (Field field : BookingRosterStudent.class.getDeclaredFields()) {
            if (field.isAnnotationPresent(ManyToOne.class)) {
                ManyToOne annotation = field.getAnnotation(ManyToOne.class);
                assertThat(annotation.fetch()).isEqualTo(FetchType.LAZY);
            }
        }
    }

    @Test
    void studentClassMembership_ManyToOne_UsesLazyFetch() {
        for (Field field : StudentClassMembership.class.getDeclaredFields()) {
            if (field.isAnnotationPresent(ManyToOne.class)) {
                ManyToOne annotation = field.getAnnotation(ManyToOne.class);
                assertThat(annotation.fetch()).isEqualTo(FetchType.LAZY);
            }
        }
    }

    @Test
    void rosterImportBatch_ManyToOne_UsesLazyFetch() {
        for (Field field : RosterImportBatch.class.getDeclaredFields()) {
            if (field.isAnnotationPresent(ManyToOne.class)) {
                ManyToOne annotation = field.getAnnotation(ManyToOne.class);
                assertThat(annotation.fetch()).isEqualTo(FetchType.LAZY);
            }
        }
    }
}
