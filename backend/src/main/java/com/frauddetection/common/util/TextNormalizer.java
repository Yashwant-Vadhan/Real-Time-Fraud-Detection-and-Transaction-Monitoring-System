package com.frauddetection.common.util;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Shared text-normalization utility (TECH_RULES §4.6):
 * trim -> lower-case ({@link Locale#ROOT}) -> collapse internal whitespace.
 */
public final class TextNormalizer {

    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private TextNormalizer() {
    }

    /**
     * Normalizes text for merchant and location comparisons.
     */
    public static String normalize(String input) {
        if (input == null) {
            return "";
        }
        String trimmed = input.trim().toLowerCase(Locale.ROOT);
        return WHITESPACE.matcher(trimmed).replaceAll(" ");
    }
}
