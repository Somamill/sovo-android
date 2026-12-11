package dev.sovo.player;

public final class SpeechClarityTest {
    private static void check(int hz, int minimum, int expected) {
        int result = SpeechClarity.levelFor(hz * 1000, (short) minimum);
        if (result != expected) throw new AssertionError(hz + " Hz: " + result);
    }

    public static void main(String[] args) {
        check(60, -1500, -600);
        check(325, -1500, -300);
        check(500, -1500, 0);
        check(1500, -1500, 0);
        check(4000, -1500, 0);
        check(6500, -1500, -175);
        check(14000, -1500, -350);
        check(60, -200, -200);
        check(14000, -100, -100);
        for (int hz = 10; hz <= 24000; hz++) {
            short level = SpeechClarity.levelFor(hz * 1000, (short) -400);
            if (level > 0 || level < -400) throw new AssertionError("Out-of-range gain");
        }
        if (new SpeechClarity().enable(0)) throw new AssertionError("Global session was enabled");
    }
}
