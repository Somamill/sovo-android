package dev.sovo.player;

public final class SkipTargetTest {
    private static void check(int track, int count, int current, int duration, int offset,
                              int expectedTrack, int expectedPosition) {
        SkipTarget actual = SkipTarget.from(track, count, current, duration, offset);
        if (actual.track != expectedTrack || actual.position != expectedPosition) {
            throw new AssertionError("Unexpected skip to track " + actual.track + " at " + actual.position);
        }
    }

    public static void main(String[] args) {
        check(0, 2, 15_000, 60_000, SkipTarget.FORWARD, 0, 45_000);
        check(0, 2, 30_000, 60_000, SkipTarget.FORWARD, 1, 0);
        check(1, 3, 55_000, 60_000, SkipTarget.FORWARD, 2, 0);
        check(1, 2, 55_000, 60_000, SkipTarget.FORWARD, 1, 59_999);
        check(1, 3, 35_000, 60_000, SkipTarget.BACK, 1, 20_000);
        check(1, 3, 5_000, 60_000, SkipTarget.BACK, 1, 0);
        check(0, 2, Integer.MAX_VALUE - 100, Integer.MAX_VALUE, SkipTarget.FORWARD, 1, 0);
        check(0, 2, 0, 0, SkipTarget.FORWARD, 0, 0);
    }
}
