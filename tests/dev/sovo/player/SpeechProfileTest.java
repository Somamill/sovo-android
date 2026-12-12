package dev.sovo.player;

public final class SpeechProfileTest {
    private static void check(boolean valid, String message) {
        if (!valid) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        if (args.length == 1 && args[0].equals("--reference-settings")) {
            System.out.println(SpeechProfile.bandCount());
            for (int i = 0; i < SpeechProfile.bandCount(); i++)
                System.out.println(SpeechProfile.cutoff(i) + " " + SpeechProfile.gain(i));
            System.out.println(SpeechProfile.LIMIT_DB + " " + SpeechProfile.OUTPUT_TRIM_DB);
            return;
        }
        java.nio.ByteBuffer pcm = java.nio.ByteBuffer.allocate(8);
        pcm.putShort((short)0).putShort((short)-3200).flip();
        check(SpeechProfile.quiet(SpeechProfile.peak(pcm, false, 0)), "quiet PCM");
        pcm.clear(); pcm.putFloat(Float.NaN).putFloat(-0.8f).flip();
        check(!SpeechProfile.quiet(SpeechProfile.peak(pcm, true, 0)), "mastered float PCM");
        check(!SpeechProfile.quiet(0.002f), "leave silence and noise floor alone");
        int previousCutoff = 0;
        for (int i = 0; i < SpeechProfile.bandCount(); i++) {
            check(SpeechProfile.cutoff(i) > previousCutoff, "cutoffs must increase");
            check(Float.isFinite(SpeechProfile.gain(i)), "gain must be finite");
            check(SpeechProfile.gain(i) + SpeechProfile.OUTPUT_TRIM_DB <= -1f,
                "full-scale speech-band signals need headroom even before the limiter responds");
            previousCutoff = SpeechProfile.cutoff(i);
        }
        check(previousCutoff >= 20000, "full audible band covered");
        check(SpeechProfile.LIMIT_DB < 0, "keep peak headroom");
        check(SpeechProfile.basicLevel(60, (short)-1500, (short)1500) == -1100, "low rumble cut");
        check(SpeechProfile.basicLevel(2500, (short)-1500, (short)1500) == 0, "speech presence");
        check(SpeechProfile.basicLevel(12000, (short)-1500, (short)1500) == -500, "high hiss cut");
        for (int hz = 20; hz <= 22000; hz += 5) {
            short level = SpeechProfile.basicLevel(hz, (short)-600, (short)1200);
            check(level >= -600 && level <= 0, "respect device limits without adding gain");
        }
        System.out.println("Speech profile, 4,397 equalizer frequency/range checks and peak headroom passed.");
    }
}
