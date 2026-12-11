package dev.sovo.player;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A reusable sort key for one directory entry. */
final class ChapterOrder implements Comparable<ChapterOrder> {
    private static final Pattern TOKENS = Pattern.compile("[0-9]+|[^0-9]+");
    private final List<String> parts = new ArrayList<>();
    private final String name;

    ChapterOrder(String name) {
        this.name = name;
        Matcher matcher = TOKENS.matcher(name);
        while (matcher.find()) {
            int start = matcher.start(), end = matcher.end();
            while (start + 1 < end && name.charAt(start) == '0') start++;
            parts.add(name.substring(start, end));
        }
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
        return byParts != 0 ? byParts : name.compareToIgnoreCase(other.name);
    }
}
