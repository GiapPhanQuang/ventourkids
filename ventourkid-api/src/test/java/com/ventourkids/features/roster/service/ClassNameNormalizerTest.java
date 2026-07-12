package com.ventourkids.features.roster.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ClassNameNormalizerTest {
    private final ClassNameNormalizer normalizer = new ClassNameNormalizer();

    @Test
    void normalizesEquivalentClassNamesToSameKey() {
        assertThat(normalizer.normalize(" 6A1 ")).isEqualTo(normalizer.normalize("6a1"));
    }
}
