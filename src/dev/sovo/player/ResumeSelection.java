package dev.sovo.player;

import java.util.List;
import java.util.function.ToLongFunction;

/** Select only a previously listened-to book, never a merely imported one. */
final class ResumeSelection {
    private ResumeSelection() {}

    static <T> T latest(List<T> books, ToLongFunction<T> lastPlayed) {
        T latest = null;
        long newest = 0;
        for (T book : books) {
            long stamp = lastPlayed.applyAsLong(book);
            if (stamp > newest) {
                latest = book;
                newest = stamp;
            }
        }
        return latest;
    }

    static boolean shouldResume(Object latestPlayed) {
        return latestPlayed != null;
    }
}
