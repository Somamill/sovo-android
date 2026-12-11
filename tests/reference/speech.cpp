// Exercise the upstream Android DynamicsProcessing implementation with the app's EQ and limiter values.
#include "DPFrequency.h"
#include <algorithm>
#include <array>
#include <cmath>
#include <cstdlib>
#include <iostream>
#include <vector>

struct Band { float cutoff, gain; };
struct Measurement { double gainDb, peak; };

static Measurement measure(const std::vector<Band>& bands, float threshold, float trim,
                           int rate, int bin, double amplitude) {
    constexpr int frames = 256;
    dp_fx::DPFrequency engine;
    engine.init(2, true, bands.size(), false, 0, false, 0, true);
    engine.configure(2 * frames, frames, rate);
    for (int channel = 0; channel < 2; ++channel) {
        auto* target = engine.getChannel(channel);
        auto* eq = target->getPreEq();
        eq->setEnabled(true);
        for (size_t i = 0; i < bands.size(); ++i)
            eq->getBand(i)->init(true, bands[i].cutoff, bands[i].gain);
        target->getLimiter()->init(true, true, 0, 1, 90, 20, threshold, trim);
    }

    std::array<float, frames * 2> input, output;
    double energy = 0, peak = 0;
    int samples = 0;
    for (int block = 0; block < 240; ++block) {
        for (int frame = 0; frame < frames; ++frame) {
            // Half-bin steps give a low tone close to 45 Hz at both sample rates.
            double phase = std::acos(-1.0) * bin * (block * frames + frame) / (2 * frames);
            input[2 * frame] = input[2 * frame + 1] = amplitude * std::sin(phase);
        }
        engine.processSamples(input.data(), output.data(), output.size());
        for (float sample : output) {
            if (!std::isfinite(sample)) std::abort();
            peak = std::max(peak, std::abs(static_cast<double>(sample)));
            if (block >= 80) { energy += sample * sample; ++samples; }
        }
    }
    return {10 * std::log10(energy / samples / (amplitude * amplitude / 2)), peak};
}

int main() {
    size_t count;
    if (!(std::cin >> count) || !count) return 1;
    std::vector<Band> bands(count);
    for (auto& band : bands)
        if (!(std::cin >> band.cutoff >> band.gain)) return 1;
    float threshold, trim;
    if (!(std::cin >> threshold >> trim)) return 1;

    for (int rate : {44100, 48000}) {
        auto rumble = measure(bands, threshold, trim, rate, 1, 0.1);
        auto speech = measure(bands, threshold, trim, rate, 52, 0.1);
        auto hiss = measure(bands, threshold, trim, rate, 256, 0.1);
        auto loud = measure(bands, threshold, trim, rate, 52, 0.99);
        std::cout << rate << " Hz: speech gain relative to rumble " << speech.gainDb - rumble.gainDb
                  << " dB, relative to hiss " << speech.gainDb - hiss.gainDb
                  << " dB, loud tone peak " << loud.peak << '\n';
        if (speech.gainDb - rumble.gainDb < 7 || speech.gainDb - hiss.gainDb < 3 ||
            loud.peak >= 1.0 || loud.peak < 0.55) return 1;
    }
}
