package dev.sovo.player;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A reusable sort key for one directory entry. */
final class ChapterOrder implements Comparable<ChapterOrder> {
    private static final Pattern TOKENS = Pattern.compile("\\p{Nd}+|\\P{Nd}+");
    private final List<String> parts = new ArrayList<>();
    private final String name;

    ChapterOrder(String name) {
        this.name = name;
        Matcher matcher = TOKENS.matcher(name);
        while (matcher.find()) {
            int start = matcher.start(), end = matcher.end();
            if (Character.isDigit(name.codePointAt(start))) {
                parts.add(normalizeDigits(name, start, end));
            } else {
                parts.add(name.substring(start, end));
            }
        }
    }

    // Normalize only decimal digit runs, not the filename itself. This supports Japanese
    // full-width chapter numbers and other Unicode digits without parsing a bounded integer.
    private static String normalizeDigits(String text, int start, int end) {
        StringBuilder digits = new StringBuilder(end - start);
        for (int i = start; i < end; ) {
            int codePoint = text.codePointAt(i);
            int digit = Character.digit(codePoint, 10);
            if (digit != 0 || digits.length() > 0) digits.append((char) ('0' + digit));
            i += Character.charCount(codePoint);
        }
        return digits.length() == 0 ? "0" : digits.toString();
    }

    private static boolean numeric(String part) {
        return part.charAt(0) >= '0' && part.charAt(0) <= '9';
    }

    @Override public int compareTo(ChapterOrder other) {
        int count = Math.min(parts.size(), other.parts.size());
        for (int i = 0; i < count; i++) {
            String left = parts.get(i), right = other.parts.get(i);
            if (numeric(left) && numeric(right)) {
                int byLength = Integer.compare(left.length(), right.length());
                if (byLength != 0) return byLength;
            }
            int byText = left.compareToIgnoreCase(right);
            if (byText != 0) return byText;
        }
        int byParts = Integer.compare(parts.size(), other.parts.size());
        if (byParts != 0) return byParts;
        int byName = name.compareToIgnoreCase(other.name);
        // Distinct case variants must not depend on the order returned by a file provider.
        return byName != 0 ? byName : name.compareTo(other.name);
    }
}
