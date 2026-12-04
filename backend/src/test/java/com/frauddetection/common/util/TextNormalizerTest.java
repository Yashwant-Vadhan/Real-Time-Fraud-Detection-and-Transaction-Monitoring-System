package com.frauddetection.common.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TextNormalizerTest {

    @Test
    void normalizesCasePaddingAndInternalWhitespace() {
        assertThat(TextNormalizer.normalize(null)).isEmpty();
        assertThat(TextNormalizer.normalize("   ")).isEmpty();
        assertThat(TextNormalizer.normalize("  Jewel   Palace  ")).isEqualTo("jewel palace");
        assertThat(TextNormalizer.normalize("\tCHENNAI\n  City\tCenter ")).isEqualTo("chennai city center");
        assertThat(TextNormalizer.normalize("Amazon.IN")).isEqualTo("amazon.in");
    }
}
