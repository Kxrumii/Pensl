// Kontrak bersama semua node: parameter ekstrem aman, hasil tidak bergantung ukuran blok, reset deterministik,
// tanpa alokasi di process, dan ekor habis. Tiap node baru ditambahkan ke daftar di bawah.
#include <algorithm>
#include <cmath>
#include <cstdint>
#include <cstring>
#include <limits>
#include <memory>
#include <string>
#include <vector>

#include "../core/constants.h"
#include "../graph/node.h"
#include "../graph/node_registry.h"
#include "../graph/node_types.h"
#include "alloc_counter.h"
#include "test_harness.h"

using namespace engine;

namespace {

struct Buf {
    std::vector<float> l, r;
    explicit Buf(size_t n = 0) : l(n, 0.0f), r(n, 0.0f) {}
};

Buf noise(size_t n, float amp) {
    Buf b(n);
    uint32_t x = 7;
    auto next = [&]() {
        x = x * 1664525u + 1013904223u;
        return (static_cast<float>(x >> 8) / 8388608.0f - 1.0f) * amp;
    };
    for (size_t i = 0; i < n; ++i) {
        b.l[i] = next();
        b.r[i] = next();
    }
    return b;
}

std::unique_ptr<Node> makeWith(int type, const std::vector<float>& params) {
    auto n = createNode(type);
    n->prepare();
    for (size_t i = 0; i < params.size(); ++i) n->setParam(static_cast<int>(i), params[i]);
    n->reset();
    return n;
}

Buf run(Node& node, const Buf& in, int block) {
    Buf out(in.l.size());
    for (size_t pos = 0; pos < in.l.size(); pos += static_cast<size_t>(block)) {
        const int n = static_cast<int>(std::min<size_t>(static_cast<size_t>(block), in.l.size() - pos));
        const StereoIn si{in.l.data() + pos, in.r.data() + pos};
        node.process(&si, 1, StereoOut{out.l.data() + pos, out.r.data() + pos}, n);
    }
    return out;
}

bool same(const Buf& a, const Buf& b) {
    return std::memcmp(a.l.data(), b.l.data(), a.l.size() * sizeof(float)) == 0 &&
           std::memcmp(a.r.data(), b.r.data(), a.r.size() * sizeof(float)) == 0;
}

float peakFrom(const Buf& b, size_t from) {
    float p = 0.0f;
    for (size_t i = from; i < b.l.size(); ++i) p = std::max({p, std::fabs(b.l[i]), std::fabs(b.r[i])});
    return p;
}

void checkContract(int type, float peakLimit = 8.0f) {
    const NodeInfo* info = nodeInfo(type);
    CHECK(info != nullptr);
    if (info == nullptr) return;
    const std::string tag = "node " + std::to_string(type);
    const auto check = [&](bool ok, const char* what) {
        if (!ok) ::testing::fail(__FILE__, __LINE__, tag + ": " + what);
    };
    const size_t count = static_cast<size_t>(info->paramCount);
    const float inf = std::numeric_limits<float>::infinity();
    const std::vector<std::vector<float>> extremes = {
        info->mins,
        info->maxs,
        std::vector<float>(count, std::numeric_limits<float>::quiet_NaN()),
        std::vector<float>(count, inf),
        std::vector<float>(count, -inf),
    };

    const Buf in = noise(48000, 0.25f);
    for (const auto& params : extremes) {
        auto node = makeWith(type, params);
        const Buf out = run(*node, in, kMaxBlock);
        bool finite = true;
        for (size_t i = 0; i < out.l.size(); ++i) finite = finite && std::isfinite(out.l[i]) && std::isfinite(out.r[i]);
        check(finite, "keluaran tidak finite pada parameter ekstrem");
        check(peakFrom(out, 0) < peakLimit, "keluaran tidak terbatas pada parameter ekstrem");
    }

    for (const auto& params : {info->defaults, info->maxs}) {
        auto reference = makeWith(type, params);
        const Buf expected = run(*reference, in, kMaxBlock);
        for (const int block : {1, 64, 480}) {
            auto node = makeWith(type, params);
            check(same(run(*node, in, block), expected), "hasil bergantung pada ukuran blok");
        }
        // Pemrosesan di tempat (out == masukan pertama) harus sama dengan buffer terpisah.
        auto inPlace = makeWith(type, params);
        Buf work = in;
        for (size_t pos = 0; pos < work.l.size(); pos += kMaxBlock) {
            const int n = static_cast<int>(std::min<size_t>(kMaxBlock, work.l.size() - pos));
            const StereoIn si{work.l.data() + pos, work.r.data() + pos};
            inPlace->process(&si, 1, StereoOut{work.l.data() + pos, work.r.data() + pos}, n);
        }
        check(same(work, expected), "pemrosesan di tempat memberi hasil berbeda");
        reference->reset();
        check(same(run(*reference, in, kMaxBlock), expected), "hasil setelah reset berbeda");
    }

    {
        auto node = makeWith(type, info->defaults);
        Buf work = noise(kMaxBlock, 0.25f);
        const StereoIn si{work.l.data(), work.r.data()};
        Buf out(kMaxBlock);
        testing::g_allocs = 0;
        testing::g_counting = true;
        for (int round = 0; round < 64; ++round) {
            for (size_t i = 0; i < count; ++i) node->setParam(static_cast<int>(i), (round & 1) ? info->maxs[i] : info->mins[i]);
            node->process(&si, 1, StereoOut{out.l.data(), out.r.data()}, kMaxBlock);
        }
        testing::g_counting = false;
        check(testing::g_allocs.load() == 0, "process atau setParam mengalokasikan memori");
    }

    {
        auto node = makeWith(type, info->defaults);
        const size_t tail = static_cast<size_t>(node->tailFrames() + node->latencyFrames());
        Buf impulse(tail + 2 * kSampleRate);
        impulse.l[0] = impulse.r[0] = 0.5f;
        const Buf out = run(*node, impulse, kMaxBlock);
        check(peakFrom(out, tail + kSampleRate) < 1e-4f, "ekor belum habis setelah tailFrames");
    }
}

}  // namespace

TEST(node_contract_tahap1) {
    for (const int type : {kGain, kPan, kMix, kDelay}) checkContract(type);
}

TEST(node_contract_saturation_tremolo_filter) {
    for (const int type : {kSaturation, kTremolo, kFilter}) checkContract(type);
}

TEST(node_contract_chorus_doubler) {
    for (const int type : {kChorus, kDoubler}) checkContract(type);
}

TEST(node_contract_reverb) { checkContract(kReverb); }

TEST(node_contract_pitch) {
    checkContract(kPitch);
    checkContract(kPitchHq);
}

TEST(node_contract_shimmer) { checkContract(kShimmer); }

TEST(node_contract_phaser) { checkContract(kPhaser); }

TEST(node_contract_flanger) { checkContract(kFlanger); }

TEST(node_contract_vibrato) { checkContract(kVibrato); }

TEST(node_contract_width) { checkContract(kWidth); }

TEST(node_contract_bitcrusher) { checkContract(kBitcrusher); }
TEST(node_contract_pendar) { checkContract(kPendar); }

// Kelima band bisa ditumpuk di satu frekuensi (5 x +18 dB), jadi puncak besar memang wajar untuk EQ;
// yang dijaga hanya keluarannya tetap finite dan di bawah penguatan teoretis.
TEST(node_contract_eq5) { checkContract(kEq5, 0.25f * 31623.0f); }

// Ekor pada setelan ekstrem: tiap parameter di batas bawah dan atasnya, satu per satu dan sekaligus. Sesudah
// tailFrames (plus tenggang 20 ms untuk respons sesaat), keluaran harus sudah 60 dB di bawah level saat sumber
// berbunyi. Ekor panjang (10 detik ke atas)
// punya tesnya sendiri per node, jadi dilewati supaya tes ini tidak lama.
TEST(node_tails_cover_extreme_settings) {
    const int types[] = {kGain,    kPan,    kDelay,   kHpf,     kEq3,       kExpander, kDeEsser, kCompressor,
                         kLimiter, kEq5,    kWidth,   kSaturation, kTremolo, kFilter,  kChorus,  kDoubler,
                         kReverb,  kPitch,  kPitchHq, kShimmer, kPhaser,    kFlanger,  kVibrato, kBitcrusher,
                         kPendar};
    const size_t stop = kSampleRate, window = kSampleRate / 10, grace = kSampleRate / 50;
    Buf source = noise(stop, 0.2f);
    for (size_t i = 0; i < stop; ++i) {
        const float s = 0.25f * static_cast<float>(std::sin(2.0 * 3.14159265358979 * 110.0 * static_cast<double>(i) / kSampleRate));
        source.l[i] += s;
        source.r[i] += s;
    }
    const auto level = [](const Buf& b, size_t from, size_t to) {
        double e = 0;
        for (size_t i = from; i < to; ++i)
            e += static_cast<double>(b.l[i]) * b.l[i] + static_cast<double>(b.r[i]) * b.r[i];
        return std::sqrt(e / static_cast<double>(2 * (to - from)));
    };
    for (const int type : types) {
        const NodeInfo* info = nodeInfo(type);
        std::vector<std::vector<float>> sets = {info->defaults, info->mins, info->maxs};
        std::vector<std::string> names = {"bawaan", "semua min", "semua maks"};
        for (size_t i = 0; i < info->defaults.size(); ++i) {
            for (const bool top : {false, true}) {
                sets.push_back(info->defaults);
                sets.back()[i] = top ? info->maxs[i] : info->mins[i];
                names.push_back("param " + std::to_string(i) + (top ? " maks" : " min"));
            }
        }
        if (type == kReverb) {  // decay terpendek dengan feed penuh
            sets.push_back(info->defaults);
            sets.back()[1] = info->mins[1];
            sets.back()[9] = info->maxs[9];
            names.push_back("decay min, feed maks");
        }
        for (size_t k = 0; k < sets.size(); ++k) {
            auto node = makeWith(type, sets[k]);
            if (node->tailFrames() >= 10 * kSampleRate) continue;
            const size_t end = stop + static_cast<size_t>(node->tailFrames() + node->latencyFrames());
            Buf in(end + grace + window);
            std::copy(source.l.begin(), source.l.end(), in.l.begin());
            std::copy(source.r.begin(), source.r.end(), in.r.begin());
            const Buf out = run(*node, in, kMaxBlock);
            const double loud = level(out, stop / 2, stop);
            const double after = level(out, end + grace, end + grace + window);
            if (loud > 1e-6 && after > 1e-3 * loud)
                ::testing::fail(__FILE__, __LINE__,
                                "node " + std::to_string(type) + " " + names[k] + ": sisa ekor " +
                                    std::to_string(20.0 * std::log10(after / loud)) + " dB, tail " +
                                    std::to_string(node->tailFrames()));
        }
    }
}
