package dev.sovo.player;

/** Speech equalizer settings in Hz and dB. Band frequencies are upper cutoffs. */
final class SpeechProfile {
    private static final int[] CUTOFFS = {100, 350, 1200, 4500, 20000};
    private static final float[] GAINS = {-9f, -2f, 0f, 2f, -3f};
    static final float LIMIT_DB = -2f;
    // Android limits the block envelope. Leave room for individual peaks after EQ.
    static final float OUTPUT_TRIM_DB = -3f;

    static int bandCount() { return CUTOFFS.length; }
    static int cutoff(int band) { return CUTOFFS[band]; }
    static float gain(int band) { return GAINS[band]; }

    /** A basic equalizer has no limiter. Leave its strongest band at unity. */
    static short basicLevel(int centerHz, short minimum, short maximum) {
        int band = 0;
        while (band < CUTOFFS.length - 1 && centerHz > CUTOFFS[band]) band++;
        int millibels = Math.round((GAINS[band] - 2f) * 100);
        return (short) Math.max(minimum, Math.min(maximum, millibels));
    }

    static float peak(java.nio.ByteBuffer samples, boolean floating, float peak) {
        int width = floating ? Float.BYTES : Short.BYTES;
        while (samples.remaining() >= width) {
            float value = floating ? samples.getFloat() : samples.getShort() / 32768f;
            if (Float.isFinite(value)) peak = Math.max(peak, Math.abs(value));
        }
        return peak;
    }
    static boolean quiet(float peak) { return peak > 0.008f && peak < 0.24f; }
    private SpeechProfile() {}
}
