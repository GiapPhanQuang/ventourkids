package com.ventourkids.features.tracking.entity;

import org.hibernate.annotations.JdbcTypeCode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNull;

class TrackerAssignmentMappingTest {

    @Test
    void mapsAssignedAtAsTimestampInsteadOfJson() throws NoSuchFieldException {
        assertNull(TrackerAssignment.class.getDeclaredField("assignedAt")
                .getAnnotation(JdbcTypeCode.class));
    }
}
