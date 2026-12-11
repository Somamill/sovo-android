package dev.sovo.player;

/** A relative skip stops at the beginning of the next file when it crosses that boundary. */
final class SkipTarget {
    static final int BACK = -15_000;
    static final int FORWARD = 30_000;

    final int track;
    final int position;

    private SkipTarget(int track, int position) {
        this.track = track;
        this.position = position;
    }

    static SkipTarget from(int track, int count, int current, int duration, int offset) {
        long requested = (long) current + offset;
        if (offset > 0 && duration > 0 && requested >= duration && track + 1 < count) {
            return new SkipTarget(track + 1, 0);
        }
        int lastPosition = Math.max(0, duration - 1);
        return new SkipTarget(track, (int) Math.max(0L, Math.min(requested, lastPosition)));
    }
}
