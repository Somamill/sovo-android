package dev.sovo.player;

import android.annotation.TargetApi;
import android.media.audiofx.AudioEffect;
import android.media.audiofx.DynamicsProcessing;
import android.media.audiofx.Equalizer;
import android.os.Build;

/** An optional effect on this player's session. Unsupported routes keep the original audio. */
final class SpeechClarity {
    static AudioEffect attach(int sessionId) {
        if (sessionId <= 0) return null;
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                AudioEffect effect = Dynamics.attach(sessionId);
                if (effect != null) return effect;
            } catch (RuntimeException unavailable) {
                // The Android version supports the API; the device may lack its effect engine.
            }
        }
        Equalizer eq = null;
        try {
            eq = new Equalizer(0, sessionId);
            short[] limits = eq.getBandLevelRange();
            if (!eq.hasControl() || !SpeechProfile.supportsCuts(limits[0], limits[1])) {
                eq.release();
                return null;
            }
            boolean cuts = false;
            for (short b = 0; b < eq.getNumberOfBands(); b++) {
                short level = SpeechProfile.basicLevel(eq.getCenterFreq(b) / 1000, limits[0], limits[1]);
                eq.setBandLevel(b, level);
                cuts |= level < 0;
            }
            if (cuts && eq.setEnabled(true) == AudioEffect.SUCCESS) return eq;
        } catch (RuntimeException unavailable) {
            // No usable equalizer for this session. Continue playing dry.
        }
        release(eq);
        return null;
    }

    static void release(AudioEffect effect) {
        if (effect == null) return;
        try {
            if (effect.hasControl() && effect.getEnabled()) effect.setEnabled(false);
        } catch (RuntimeException unavailable) {
            // Disconnecting the audio route can invalidate the effect before the player closes.
        } finally {
            effect.release();
        }
    }

    @TargetApi(28)
    private static final class Dynamics {
        static AudioEffect attach(int sessionId) {
            int bands = SpeechProfile.bandCount();
            DynamicsProcessing.Eq eq = new DynamicsProcessing.Eq(true, true, bands);
            for (int b = 0; b < bands; b++) {
                eq.setBand(b, new DynamicsProcessing.EqBand(true, SpeechProfile.cutoff(b), SpeechProfile.gain(b)));
            }
            DynamicsProcessing.Config config = new DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION, 2, true, bands, false, 0, false, 0, true)
                .setPreEqAllChannelsTo(eq)
                .setLimiterAllChannelsTo(new DynamicsProcessing.Limiter(
                    true, true, 0, 1f, 90f, 20f, SpeechProfile.LIMIT_DB, SpeechProfile.OUTPUT_TRIM_DB))
                .build();
            DynamicsProcessing effect = new DynamicsProcessing(0, sessionId, config);
            try {
                if (effect.setEnabled(true) == AudioEffect.SUCCESS) return effect;
            } catch (RuntimeException unavailable) {
                release(effect);
                throw unavailable;
            }
            release(effect);
            return null;
        }
    }

    private SpeechClarity() {}
}
