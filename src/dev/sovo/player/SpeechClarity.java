package dev.sovo.player;

import android.media.audiofx.AudioEffect;
import android.media.audiofx.Equalizer;

/** One optional equalizer on the active player's audio session. */
final class SpeechClarity {
    private Equalizer effect;

    boolean enable(int sessionId) {
        if (effect != null) return true;
        if (sessionId <= 0) return false;
        Equalizer candidate = null;
        try {
            candidate = new Equalizer(0, sessionId);
            if (!candidate.hasControl()) return false;
            short[] range = candidate.getBandLevelRange();
            if (range[0] >= 0 || range[1] < 0) return false;
            boolean shaped = false;
            short count = candidate.getNumberOfBands();
            for (short band = 0; band < count; band++) {
                short level = levelFor(candidate.getCenterFreq(band), range[0]);
                candidate.setBandLevel(band, level);
                shaped |= level < 0;
            }
            if (!shaped || candidate.setEnabled(true) != AudioEffect.SUCCESS) return false;
            effect = candidate;
            candidate = null;
            return true;
        } catch (RuntimeException unavailable) {
            // Some devices or output routes do not provide a session equalizer.
            return false;
        } finally {
            if (candidate != null) candidate.release();
        }
    }

    void release() {
        if (effect == null) return;
        try {
            if (effect.hasControl()) effect.setEnabled(false);
        } catch (RuntimeException unavailable) {
            // A disconnected audio route can invalidate the effect before the player closes.
        } finally {
            effect.release();
            effect = null;
        }
    }

    boolean enabled() { return effect != null; }

    // Equalizer frequencies are millihertz, levels are millibels. Keep voice bands at unity.
    static short levelFor(int centerMilliHz, short minimum) {
        double hz = centerMilliHz / 1000.0;
        double bass = Math.max(0, Math.min(1, (500 - hz) / 350));
        double hiss = Math.max(0, Math.min(1, (hz - 4000) / 5000));
        return (short) Math.max(minimum, Math.round(-600 * bass - 350 * hiss));
    }
}
