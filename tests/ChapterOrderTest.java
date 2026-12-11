package dev.sovo.player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class ChapterOrderTest {
    public static void main(String[] args) {
        check(new String[]{"disc 10", "disc 2", "disc 1"}, "disc 1", "disc 2", "disc 10");
        check(new String[]{"track0009a", "track9", "track09"}, "track09", "track9", "track0009a");
        check(new String[]{"disc2-10", "disc02-03", "disc2-2"}, "disc2-2", "disc02-03", "disc2-10");
        check(new String[]{"10000000000000000000", "9999999999999999999", "0", "000"},
              "0", "000", "9999999999999999999", "10000000000000000000");
        check(new String[]{"第10章", "第2章", "第1章"}, "第1章", "第2章", "第10章");
        check(new String[]{"part02", "Part2", "part1"}, "part1", "part02", "Part2");
    }

    private static void check(String[] input, String... expected) {
        List<String> names = new ArrayList<>(Arrays.asList(input));
        names.sort((a, b) -> new ChapterOrder(a).compareTo(new ChapterOrder(b)));
        if (!names.equals(Arrays.asList(expected))) throw new AssertionError(names);
    }
}
