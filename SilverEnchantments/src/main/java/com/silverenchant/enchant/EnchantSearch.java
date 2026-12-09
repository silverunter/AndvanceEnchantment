package com.silverenchant.enchant;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/** Literal query shared by the inventory and other catalog views. */
public final class EnchantSearch {
    private static final Pattern SEPARATORS = Pattern.compile("[\\s_\\-]+", Pattern.UNICODE_CHARACTER_CLASS);
    private final String normalized;

    private EnchantSearch(String normalized) { this.normalized = normalized; }

    public static EnchantSearch query(String input) {
        if (input == null || input.length() > 128 || input.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Invalid search text");
        }
        String normalized = normalize(input);
        if (normalized.codePointCount(0, normalized.length()) > 48) {
            throw new IllegalArgumentException("Search text too long");
        }
        return new EnchantSearch(normalized);
    }

    public boolean active() { return !normalized.isEmpty(); }

    public boolean matches(EnchantDefinition definition) {
        return !active() || normalize(definition.id()).contains(normalized)
                || normalize(definition.displayNamePlain()).contains(normalized);
    }

    private static String normalize(String input) {
        return SEPARATORS.matcher(Normalizer.normalize(input, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT)).replaceAll(" ").strip();
    }
}
