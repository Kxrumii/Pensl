// Tes node Tahap 1: Gain, Pan, Mix, Delay.
#include <cmath>
#include <cstdint>
#include <cstring>
#include <memory>
#include <vector>

#include "../graph/node.h"
#include "../graph/node_registry.h"
#include "../graph/node_types.h"
#include "test_harness.h"

using namespace engine;

namespace {

struct Stereo {
    std::vector<float> l, r;
    explicit Stereo(size_t n = 0) : l(n, 0.0f), r(n, 0.0f) {}
};

// Pembangkit acak deterministik (LCG) supaya tes tidak bergantung pada platform.
Stereo noise(size_t n, uint32_t seed, float amp = 0.5f) {
    Stereo s(n);
    uint32_t x = seed;
    auto next = [&]() {
        x = x * 1664525u + 1013904223u;
        return (static_cast<float>(x >> 8) / 8388608.0f - 1.0f) * amp;
    };
    for (size_t i = 0; i < n; ++i) {
        s.l[i] = next();
        s.r[i] = next();
    }
    return s;
}

std::unique_ptr<Node> make(int type) {
    auto n = createNode(type);
    n->prepare();
    n->reset();
    return n;
}

// Proses satu-masukan dalam potongan `block` frame.
Stereo run1(Node& node, const Stereo& in, int block) {
    Stereo out(in.l.size());
    for (size_t pos = 0; pos < in.l.size(); pos += block) {
        const int n = static_cast<int>(std::min<size_t>(block, in.l.size() - pos));
        StereoIn si{in.l.data() + pos, in.r.data() + pos};
        StereoOut so{out.l.data() + pos, out.r.data() + pos};
        node.process(&si, 1, so, n);
    }
    return out;
}

bool bitEqual(const std::vector<float>& a, const std::vector<float>& b) {
    return a.size() == b.size() && std::memcmp(a.data(), b.data(), a.size() * sizeof(float)) == 0;
}

bool allFinite(const Stereo& s) {
    for (size_t i = 0; i < s.l.size(); ++i)
        if (!std::isfinite(s.l[i]) || !std::isfinite(s.r[i])) return false;
    return true;
}

}  // namespace

TEST(gain_minus_6_02_db_halves_signal) {
    auto g = make(kGain);
    g->setParam(0, -6.0206f);
    g->reset();  // reset memasang nilai target langsung (tanpa ramp)
    Stereo in = noise(2000, 1);
    Stereo out = run1(*g, in, 256);
    for (size_t i = 0; i < in.l.size(); ++i) {
        CHECK_NEAR(out.l[i], 0.5f * in.l[i], 1e-4);
        CHECK_NEAR(out.r[i], 0.5f * in.r[i], 1e-4);
    }
}

TEST(gain_0_db_is_bit_exact) {
    auto g = make(kGain);
    Stereo in = noise(3000, 2);
    Stereo out = run1(*g, in, 480);
    CHECK(bitEqual(in.l, out.l));
    CHECK(bitEqual(in.r, out.r));
}

TEST(gain_param_change_ramps_over_480_frames) {
    auto g = make(kGain);
    g->setParam(0, -60.0f);  // tanpa reset: ramp 10 ms
    Stereo in(2000);
    for (auto& v : in.l) v = 1.0f;
    Stereo out = run1(*g, in, 100);
    CHECK(out.l[0] < 1.0f && out.l[0] > 0.99f);   // belum melompat
    CHECK_NEAR(out.l[479], 0.001f, 1e-6);          // sampai target tepat di sampel ke-480
    CHECK_NEAR(out.l[1999], 0.001f, 1e-6);
}

TEST(pan_law) {
    auto p = make(kPan);
    Stereo in(500);
    for (size_t i = 0; i < 500; ++i) in.l[i] = in.r[i] = 1.0f;
    p->setParam(0, 0.5f);
    p->reset();
    Stereo out = run1(*p, in, 128);
    CHECK_NEAR(out.l[499], 0.70711f, 1e-5);
    CHECK_NEAR(out.r[499], 1.0f, 1e-5);
    p->setParam(0, -1.0f);
    p->reset();
    out = run1(*p, in, 128);
    CHECK_NEAR(out.l[499], 1.0f, 1e-5);
    CHECK_NEAR(out.r[499], 0.0f, 1e-5);
    p->setParam(0, 0.0f);
    p->reset();
    out = run1(*p, in, 128);
    CHECK_NEAR(out.l[499], 1.0f, 1e-6);
    CHECK_NEAR(out.r[499], 1.0f, 1e-6);
}

TEST(mix_sums_inputs_with_gains) {
    auto m = make(kMix);
    m->setParam(0, 1.0f);
    m->setParam(1, 0.5f);
    m->reset();
    Stereo a = noise(1000, 3), b = noise(1000, 4), silent(1000);
    StereoIn ins[4] = {{a.l.data(), a.r.data()}, {b.l.data(), b.r.data()},
                       {silent.l.data(), silent.r.data()}, {silent.l.data(), silent.r.data()}};
    Stereo out(1000);
    StereoOut so{out.l.data(), out.r.data()};
    m->process(ins, 4, so, 1000);
    for (size_t i = 0; i < 1000; ++i) {
        CHECK_NEAR(out.l[i], a.l[i] + 0.5f * b.l[i], 1e-6);
        CHECK_NEAR(out.r[i], a.r[i] + 0.5f * b.r[i], 1e-6);
    }
}

TEST(delay_impulse_train) {
    auto d = make(kDelay);
    d->setParam(0, 10.0f);  // 480 frame
    d->setParam(1, 0.5f);
    d->setParam(2, 1.0f);
    d->reset();
    Stereo in(2000);
    in.l[0] = in.r[0] = 1.0f;
    Stereo out = run1(*d, in, 333);
    CHECK_NEAR(out.l[0], 0.0f, 1e-6);  // mix=1: hanya sinyal wet
    CHECK_NEAR(out.l[480], 1.0f, 1e-6);
    CHECK_NEAR(out.l[960], 0.5f, 1e-6);
    CHECK_NEAR(out.l[1440], 0.25f, 1e-6);
    CHECK_NEAR(out.r[960], 0.5f, 1e-6);
    CHECK_NEAR(out.l[481], 0.0f, 1e-6);
}

TEST(delay_mix_zero_passes_input_through_bit_exact) {
    auto d = make(kDelay);
    d->setParam(2, 0.0f);
    d->reset();
    Stereo in = noise(5000, 5);
    Stereo out = run1(*d, in, 480);
    CHECK(bitEqual(in.l, out.l));
    CHECK(bitEqual(in.r, out.r));
}

TEST(delay_tail_frames) {
    auto d = make(kDelay);
    d->setParam(0, 10.0f);
    d->setParam(1, 0.5f);
    d->reset();
    CHECK_EQ(d->tailFrames(), 7680);
    d->setParam(1, 0.0f);
    d->reset();
    CHECK_EQ(d->tailFrames(), 480);
    d->setParam(0, 2000.0f);
    d->setParam(1, 0.95f);
    d->reset();
    CHECK_EQ(d->tailFrames(), 20 * 48000);  // dibatasi 10 detik
    CHECK_EQ(d->latencyFrames(), 0);
}

TEST(node_params_sanitized) {
    const float bad[] = {std::nanf(""), std::numeric_limits<float>::infinity(),
                         -std::numeric_limits<float>::infinity(), -1e9f, 1e9f};
    for (int t : {static_cast<int>(kGain), static_cast<int>(kPan), static_cast<int>(kMix), static_cast<int>(kDelay)}) {
        auto node = createNode(t);
        node->prepare();
        const int maxIn = nodeInfo(t)->maxInputs;
        for (int p = 0; p < node->paramCount(); ++p) {
            for (float v : bad) {
                node->setParam(p, v);
                node->reset();
                Stereo in = noise(3000, 6 + static_cast<uint32_t>(p));
                Stereo out(3000);
                Stereo zero(3000);
                StereoIn ins[4];
                for (int i = 0; i < maxIn; ++i) ins[i] = {in.l.data(), in.r.data()};
                StereoOut so{out.l.data(), out.r.data()};
                node->process(ins, maxIn, so, 3000);
                CHECK(allFinite(out));
            }
        }
        // Indeks di luar rentang tidak boleh crash.
        node->setParam(-1, 0.5f);
        node->setParam(node->paramCount(), 0.5f);
    }
}

TEST(nodes_are_block_size_invariant) {
    const size_t N = 4096;
    for (int t : {static_cast<int>(kGain), static_cast<int>(kPan), static_cast<int>(kDelay)}) {
        Stereo in = noise(N, 77);
        Stereo ref;
        bool first = true;
        for (int block : {1, 7, 64, 480, 1024}) {
            auto node = make(t);
            // Perubahan parameter tanpa reset: ramp harus identik di semua ukuran blok.
            if (t == kGain) node->setParam(0, -12.0f);
            if (t == kPan) node->setParam(0, 0.7f);
            if (t == kDelay) {
                node->setParam(0, 25.3f);
                node->setParam(1, 0.6f);
                node->setParam(2, 0.5f);
            }
            Stereo out = run1(*node, in, block);
            if (first) {
                ref = out;
                first = false;
            } else {
                CHECK(bitEqual(ref.l, out.l));
                CHECK(bitEqual(ref.r, out.r));
            }
        }
    }
}

TEST(mix_is_block_size_invariant) {
    const size_t N = 3000;
    Stereo a = noise(N, 10), b = noise(N, 11), c = noise(N, 12), d = noise(N, 13);
    Stereo ref;
    bool first = true;
    for (int block : {1, 7, 480, 1024}) {
        auto m = make(kMix);
        m->setParam(0, 0.3f);
        m->setParam(2, 1.7f);
        Stereo out(N);
        for (size_t pos = 0; pos < N; pos += block) {
            const int n = static_cast<int>(std::min<size_t>(block, N - pos));
            StereoIn ins[4] = {{a.l.data() + pos, a.r.data() + pos}, {b.l.data() + pos, b.r.data() + pos},
                               {c.l.data() + pos, c.r.data() + pos}, {d.l.data() + pos, d.r.data() + pos}};
            StereoOut so{out.l.data() + pos, out.r.data() + pos};
            m->process(ins, 4, so, n);
        }
        if (first) {
            ref = out;
            first = false;
        } else {
            CHECK(bitEqual(ref.l, out.l));
            CHECK(bitEqual(ref.r, out.r));
        }
    }
}

TEST(nodes_support_in_place_processing) {
    for (int t : {static_cast<int>(kGain), static_cast<int>(kPan), static_cast<int>(kDelay)}) {
        Stereo in = noise(2000, 21);
        auto a = make(t);
        auto b = make(t);
        if (t == kGain) { a->setParam(0, -9.0f); b->setParam(0, -9.0f); }
        if (t == kPan) { a->setParam(0, -0.4f); b->setParam(0, -0.4f); }
        Stereo separate = run1(*a, in, 256);
        Stereo inplace = in;
        for (size_t pos = 0; pos < 2000; pos += 256) {
            const int n = static_cast<int>(std::min<size_t>(256, 2000 - pos));
            StereoIn si{inplace.l.data() + pos, inplace.r.data() + pos};
            StereoOut so{inplace.l.data() + pos, inplace.r.data() + pos};
            b->process(&si, 1, so, n);
        }
        CHECK(bitEqual(separate.l, inplace.l));
        CHECK(bitEqual(separate.r, inplace.r));
    }
}

// Width: width, bassMonoHz
TEST(width_zero_is_mono) {
    auto node = make(kWidth);
    node->setParam(0, 0.0f);
    node->reset();
    const Stereo out = run1(*node, noise(4800, 5), 256);
    for (size_t i = 0; i < out.l.size(); i += 37) CHECK_NEAR(out.l[i], out.r[i], 1e-7);
}

TEST(width_one_is_identity) {
    auto node = make(kWidth);
    const Stereo in = noise(4800, 5);
    const Stereo out = run1(*node, in, 256);
    for (size_t i = 0; i < out.l.size(); i += 37) {
        CHECK_NEAR(out.l[i], in.l[i], 1e-6);
        CHECK_NEAR(out.r[i], in.r[i], 1e-6);
    }
}

TEST(width_bass_mono_keeps_highs) {
    for (const auto& [hz, low] : {std::pair<double, bool>{60.0, true}, {2000.0, false}}) {
        Stereo in(48000);
        for (size_t i = 0; i < in.l.size(); ++i) {
            in.l[i] = 0.4f * static_cast<float>(std::sin(2.0 * 3.14159265358979323846 * hz * static_cast<double>(i) / 48000.0));
            in.r[i] = -in.l[i];
        }
        auto node = make(kWidth);
        node->setParam(1, 200.0f);
        node->reset();
        const Stereo out = run1(*node, in, 256);
        double before = 0, after = 0;
        for (size_t i = 24000; i < in.l.size(); ++i) {
            before += static_cast<double>(in.l[i]) * in.l[i];
            after += static_cast<double>(out.l[i]) * out.l[i];
        }
        const double change = 10.0 * std::log10(after / before + 1e-12);
        if (low) CHECK(change <= -10.0);
        else CHECK(change > -1.0);
    }
}

// EQ5: lowFreq, lowGainDb, peak1..3 (Freq, GainDb, Q), highFreq, highGainDb
namespace {

// Penguatan (dB) node EQ5 pada sinus `hz` dengan satu parameter gain diubah.
double eq5GainDb(int gainParam, float gainDb, double hz) {
    auto node = make(kEq5);
    if (gainParam >= 0) node->setParam(gainParam, gainDb);
    node->reset();
    Stereo in(48000);
    for (size_t i = 0; i < in.l.size(); ++i)
        in.l[i] = in.r[i] = 0.1f * static_cast<float>(std::sin(2.0 * 3.14159265358979323846 * hz * static_cast<double>(i) / 48000.0));
    const Stereo out = run1(*node, in, 256);
    double before = 0, after = 0;
    for (size_t i = 24000; i < in.l.size(); ++i) {
        before += static_cast<double>(in.l[i]) * in.l[i];
        after += static_cast<double>(out.l[i]) * out.l[i];
    }
    return 10.0 * std::log10(after / before);
}

}  // namespace

TEST(eq5_flat_is_identity) {
    auto node = make(kEq5);
    const Stereo in = noise(48000, 9);
    const Stereo out = run1(*node, in, 256);
    for (size_t i = 0; i < in.l.size(); i += 11) {
        CHECK_NEAR(out.l[i], in.l[i], 1e-5);
        CHECK_NEAR(out.r[i], in.r[i], 1e-5);
    }
}

TEST(eq5_each_peak_boosts_its_frequency) {
    CHECK_NEAR(eq5GainDb(3, 12.0f, 300.0), 12.0, 0.5);
    CHECK_NEAR(eq5GainDb(6, 12.0f, 1000.0), 12.0, 0.5);
    CHECK_NEAR(eq5GainDb(9, 12.0f, 3500.0), 12.0, 0.5);
}

TEST(eq5_shelves_boost_ends) {
    CHECK_NEAR(eq5GainDb(1, 12.0f, 25.0), 12.0, 0.6);
    CHECK_NEAR(eq5GainDb(1, 12.0f, 2000.0), 0.0, 0.3);
    CHECK_NEAR(eq5GainDb(12, 12.0f, 18000.0), 12.0, 0.6);
    CHECK_NEAR(eq5GainDb(12, 12.0f, 500.0), 0.0, 0.3);
}
