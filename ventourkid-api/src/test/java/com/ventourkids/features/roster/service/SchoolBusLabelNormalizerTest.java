package com.ventourkids.features.roster.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SchoolBusLabelNormalizerTest {

    @Test
    void canonicalize_stripsClassSuffixAndPadsNumber() {
        assertThat(SchoolBusLabelNormalizer.canonicalize("Xe Số 01: Lớp 1B+1C"))
                .isEqualTo("XE_SO_01");
        assertThat(SchoolBusLabelNormalizer.canonicalize("xe so 2"))
                .isEqualTo("XE_SO_02");
        assertThat(SchoolBusLabelNormalizer.canonicalize("XE SỐ 003 — lớp 5A"))
                .isEqualTo("XE_SO_03");
        assertThat(SchoolBusLabelNormalizer.canonicalize("Xe 01"))
                .isEqualTo("XE_SO_01");
        assertThat(SchoolBusLabelNormalizer.canonicalize("xe02"))
                .isEqualTo("XE_SO_02");
    }

    @Test
    void canonicalize_blankOrUnrecognized_returnsNull() {
        assertThat(SchoolBusLabelNormalizer.canonicalize(null)).isNull();
        assertThat(SchoolBusLabelNormalizer.canonicalize("  ")).isNull();
        assertThat(SchoolBusLabelNormalizer.canonicalize("Bus A")).isNull();
    }

    @Test
    void displayLabel_fromCanonical() {
        assertThat(SchoolBusLabelNormalizer.displayLabel("XE_SO_01")).isEqualTo("Xe số 01");
        assertThat(SchoolBusLabelNormalizer.displayFromRaw("Xe Số 12: Lớp 3A"))
                .isEqualTo("Xe số 12");
    }
}
