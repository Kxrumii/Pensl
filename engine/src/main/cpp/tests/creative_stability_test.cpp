// Tes dari review akhir Tahap 3: kestabilan shimmer dua arah, perubahan parameter saat jalan, dan ekor ekspor.
#include <unistd.h>

#include <algorithm>
#include <cmath>
#include <cstdio>
#include <filesystem>
#include <string>
#include <vector>

#include "io/pcm_cache.h"
#include "node_test_util.h"
#include "test_harness.h"
#include "tools/render_chain.h"

using namespace engine;
using namespace nodetest;

namespace {

float maxStep(const std::vector<float>& x, size_t from = 1) {
    float m = 0.0f;
    for (size_t i = from; i < x.size(); ++i) m = std::max(m, std::fabs(x[i] - x[i - 1]));
    return m;
}

void silence(Buf& b, size_t from) {
    for (size_t i = from; i < b.size(); ++i) b.l[i] = b.r[i] = 0.0f;
}

// Nada 2 detik lalu senyap; ekor yang stabil sudah jauh turun pada detik ke-20 sampai 24.
void checkShimmerDies(float size, float decay, float damping, float algorithm) {
    Buf in = sine(24 * 48000, 440.0, 0.5f);
    silence(in, 2 * 48000);
    const Buf out = run(kShimmer, {size, decay, damping, 1.0f, 2.0f, 1.0f, algorithm, 0.0f}, in);
    const double early = rms(out.l, 3 * 48000, 4 * 48000);
    const double late = rms(out.l, 23 * 48000, 24 * 48000);
    if (!(late < 0.1 * early && late < 0.003)) {
        ::testing::fail(__FILE__, __LINE__,
                        "shimmer dua arah tidak meluruh: size " + std::to_string(size) + " decay " + std::to_string(decay) +
                            " damping " + std::to_string(damping) + " algoritma " + std::to_string(algorithm) +
                            " rms detik ke-23 " + std::to_string(late));
    }
}

}  // namespace

TEST(shimmer_both_directions_decay_at_every_size) {
    for (int k = 0; k <= 50; ++k) {
        const float size = 0.02f * static_cast<float>(k);
        checkShimmerDies(size, 12.0f, 0.0f, 0.0f);
        checkShimmerDies(size, 12.0f, 0.4f, 0.0f);
    }
    for (int k = 0; k <= 10; ++k) checkShimmerDies(0.1f * static_cast<float>(k), 12.0f, 0.0f, 1.0f);
    checkShimmerDies(0.22f, 6.0f, 0.0f, 1.0f);
}

TEST(shimmer_reenabled_path_does_not_replay_old_audio) {
    for (const float algorithm : {0.0f, 1.0f}) {
        for (const int param : {4, 6}) {  // direction, algorithm
            auto node = make(kShimmer, {0.5f, 0.5f, 0.4f, 1.0f, 0.0f, 1.0f, algorithm, 0.0f});
            run(*node, sine(48000, 440.0, 0.5f));
            node->setParam(param, param == 4 ? 1.0f : 1.0f - algorithm);
            run(*node, Buf(10 * 48000));
            node->setParam(param, param == 4 ? 0.0f : algorithm);
            const Buf out = run(*node, Buf(48000));
            CHECK(peak(out.l, 0, out.size()) < 1e-3f);
        }
    }
}

TEST(granular_back_to_unison_is_one_clean_tap) {
    const Buf in = noise(4 * 48000, 0.3f);
    auto played = make(kPitch, {7.0f, 0.0f, 1.0f});
    Buf first(48000), rest(3 * 48000);
    for (size_t i = 0; i < first.size(); ++i) first.l[i] = first.r[i] = in.l[i];
    for (size_t i = 0; i < rest.size(); ++i) rest.l[i] = rest.r[i] = in.l[first.size() + i];
    run(*played, first);
    played->setParam(0, 0.0f);
    const Buf after = run(*played, rest);
    Buf mono(in.size());
    mono.l = in.l;
    mono.r = in.l;
    const Buf fresh = run(kPitch, {0.0f, 0.0f, 1.0f}, mono);
    float worst = 0.0f;
    for (size_t i = after.size() - 48000; i < after.size(); ++i)
        worst = std::max(worst, std::fabs(after.l[i] - fresh.l[first.size() + i]));
    CHECK(worst < 1e-4f);
}

TEST(wet_low_cut_sweep_to_off_does_not_click) {
    auto node = make(kDelay, {100.0f, 0.0f, 1.0f, 0.0f, 200.0f, 20000.0f, 0.0f});
    const Buf in = sine(48000, 80.0, 0.5f);
    run(*node, in);
    node->setParam(4, 20.0f);
    const Buf off = run(*node, in);
    CHECK(maxStep(off.l) < 0.02f);
    run(*node, Buf(5 * 48000));
    node->setParam(4, 200.0f);
    const Buf again = run(*node, Buf(48000));
    CHECK(peak(again.l, 0, again.size()) < 1e-3f);
}

TEST(delay_time_changes_do_not_spike) {
    struct Case {
        int type;
        std::vector<float> params;
        int index;
        float to;
    };
    const std::vector<Case> cases = {
        {kDelay, {300.0f, 0.0f, 1.0f, 0.0f, 20.0f, 20000.0f, 0.0f}, 0, 500.0f},
        {kReverb, {0.5f, 1.0f, 0.5f, 20.0f, 1.0f, 1.0f, 20.0f, 20000.0f, 0.0f}, 3, 250.0f},
        {kDoubler, {5.0f, 8.0f, 1.0f, 1.0f}, 0, 60.0f},
    };
    for (const Case& c : cases) {
        auto node = make(c.type, c.params);
        const Buf in = sine(48000, 220.0, 0.5f);
        const Buf before = run(*node, in);
        node->setParam(c.index, c.to);
        const Buf after = run(*node, in);
        const float steady = maxStep(before.l, 24000);
        CHECK(maxStep(after.l) < 1.6f * steady + 0.005f);
    }
}

TEST(long_delay_export_ends_quietly) {
    const std::string in = (std::filesystem::temp_directory_path() / ("tail_" + std::to_string(::getpid()) + ".fxpc")).string();
    const std::string out = in + ".wav";
    const Buf tone = sine(48000, 220.0, 0.5f);
    CHECK(writePcmCache(in, tone.l.data(), tone.r.data(), 48000));
    for (const char* spec : {"delay:timeMs=1000,feedback=0.85,mix=0.5", "delay:timeMs=2000,feedback=0.95,mix=0.5"}) {
        std::string error;
        CHECK(tools::renderChain(in, out, {spec}, error));
        std::FILE* f = std::fopen(out.c_str(), "rb");
        CHECK(f != nullptr);
        if (f == nullptr) return;
        std::fseek(f, -static_cast<long>(4800 * 8), SEEK_END);
        std::vector<float> end(9600);
        CHECK(std::fread(end.data(), sizeof(float), end.size(), f) == end.size());
        std::fclose(f);
        float top = 0.0f;
        for (size_t i = 0; i < end.size(); ++i) top = std::max(top, std::fabs(end[i]));
        CHECK(top < 0.01f);
        CHECK(std::fabs(end[end.size() - 2]) < 1e-4f);
    }
    std::filesystem::remove(in);
    std::filesystem::remove(out);
}

namespace {

double rmsOf(const nodetest::Buf& b, size_t from, size_t to) {
    double sum = 0;
    for (size_t i = from; i < to; ++i) sum += static_cast<double>(b.l[i]) * b.l[i] + static_cast<double>(b.r[i]) * b.r[i];
    return std::sqrt(sum / (2.0 * static_cast<double>(to - from)));
}

void checkWetLevel(int type, const std::vector<float>& params) {
    const auto in = nodetest::noise(192000, 0.25f);
    const auto out = nodetest::run(type, params, in);
    const double db = 20.0 * std::log10(rmsOf(out, 96000, 192000) / rmsOf(in, 96000, 192000));
    std::printf("  level wet tipe %d: %.1f dB\n", type, db);
    CHECK(std::fabs(db) <= 3.0);
}

}  // namespace

TEST(reverb_wet_level_matches_input) {
    checkWetLevel(engine::kReverb, {0.6f, 2.5f, 0.5f, 20, 1, 1, 20, 20000, 0});
}

TEST(shimmer_wet_level_matches_input) {
    checkWetLevel(engine::kShimmer, {0.6f, 2.5f, 0.4f, 0.4f, 0, 1, 0, 0});
}

// Nada tunggal keras tepat di puncak resonansi tidak boleh membuat keluaran meledak.
TEST(reverb_wet_stays_bounded_at_resonance) {
    float worst = 0.0f;
    for (int type : {static_cast<int>(engine::kReverb), static_cast<int>(engine::kShimmer)}) {
        for (int hz = 100; hz <= 4000; hz += 100) {
            const std::vector<float> params = type == engine::kReverb
                ? std::vector<float>{0, 12, 0, 0, 1, 1, 20, 20000, 0}
                : std::vector<float>{0, 12, 0, 1, 0, 1, 0, 0};
            const auto out = nodetest::run(type, params, nodetest::sine(96000, hz, 1.0f));
            for (size_t i = 0; i < out.size(); ++i) worst = std::max({worst, std::fabs(out.l[i]), std::fabs(out.r[i])});
        }
    }
    std::printf("  puncak terburuk: %.2f\n", worst);
    CHECK(worst <= 2.0f);
}

// Kekerasan wet tidak boleh ikut melonjak saat decay dipanjangkan.
TEST(reverb_wet_level_is_steady_across_decay) {
    for (const float decay : {0.5f, 2.5f, 8.0f, 12.0f}) checkWetLevel(engine::kReverb, {0.5f, decay, 0.3f, 20, 1, 1, 20, 20000, 0});
}

TEST(shimmer_fifths_decay_in_both_directions) {
    for (const float interval : {0.0f, 1.0f}) {
        for (int k = 0; k <= 10; ++k) {
            const float size = 0.1f * static_cast<float>(k);
            for (const float algorithm : {0.0f, 1.0f}) {
                Buf in = sine(24 * 48000, 440.0, 0.5f);
                for (size_t i = 2 * 48000; i < in.size(); ++i) in.l[i] = in.r[i] = 0.0f;
                const Buf out = run(engine::kShimmer, {size, 12, 0, 1, 2, 1, algorithm, 0, 20, 20000, interval}, in);
                double early = 0, late = 0;
                for (size_t i = 3 * 48000; i < 4 * 48000; ++i) early += static_cast<double>(out.l[i]) * out.l[i];
                for (size_t i = 23 * 48000; i < 24 * 48000; ++i) late += static_cast<double>(out.l[i]) * out.l[i];
                CHECK(late < 0.01 * early);
            }
        }
    }
}

TEST(feed_full_still_decays) {
    Buf in = noise(20 * 48000, 0.4f);
    for (size_t i = 48000; i < in.size(); ++i) in.l[i] = in.r[i] = 0.0f;
    const auto peakIn = [](const Buf& b, size_t from, size_t to) {
        float p = 0.0f;
        for (size_t i = from; i < to; ++i) p = std::max({p, std::fabs(b.l[i]), std::fabs(b.r[i])});
        return p;
    };
    for (int k = 0; k <= 10; ++k) {
        const float size = 0.1f * static_cast<float>(k);
        std::vector<Buf> outs;
        for (const float direction : {0.0f, 1.0f, 2.0f})
            outs.push_back(run(engine::kShimmer, {size, 12, 0, 1, direction, 1, 0, 0, 20, 20000, 2, 0, 1}, in));
        outs.push_back(run(engine::kReverb, {size, 12, 0, 0, 1, 1, 20, 20000, 0, 1}, in));
        for (const Buf& out : outs) CHECK(peakIn(out, 18 * 48000, 20 * 48000) < 0.5f * peakIn(out, 4 * 48000, 6 * 48000));
    }
}

TEST(feed_thickens_tail) {
    Buf in = sine(4 * 48000, 330.0, 0.4f);
    for (size_t i = 48000; i < in.size(); ++i) in.l[i] = in.r[i] = 0.0f;
    for (int type : {static_cast<int>(engine::kReverb), static_cast<int>(engine::kShimmer)}) {
        const bool reverb = type == engine::kReverb;
        const Buf dry = run(type, reverb ? std::vector<float>{0.6f, 4, 0.3f, 0, 1, 1, 20, 20000, 0, 0}
                                         : std::vector<float>{0.6f, 4, 0.3f, 0.4f, 0, 1, 0, 0, 20, 20000, 2, 0, 0}, in);
        const Buf wet = run(type, reverb ? std::vector<float>{0.6f, 4, 0.3f, 0, 1, 1, 20, 20000, 0, 1}
                                         : std::vector<float>{0.6f, 4, 0.3f, 0.4f, 0, 1, 0, 0, 20, 20000, 2, 0, 1}, in);
        double diff = 0, ref = 1e-30;
        for (size_t i = 48000; i < 144000; ++i) {
            diff += static_cast<double>(wet.l[i] - dry.l[i]) * (wet.l[i] - dry.l[i]);
            ref += static_cast<double>(dry.l[i]) * dry.l[i];
        }
        const double change = 10.0 * std::log10(diff / ref + 1e-30);
        std::printf("    feed tipe %d: perubahan ekor %.1f dB\n", type, change);
        CHECK(change > -20.0);
    }
}
