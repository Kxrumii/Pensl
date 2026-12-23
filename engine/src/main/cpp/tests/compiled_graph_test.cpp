// Tes graf terkompilasi: urutan, pemangkasan, kompensasi latensi, bypass, ekor, dan invariansi ukuran blok.
#include <algorithm>
#include <cmath>
#include <cstring>
#include <limits>
#include <memory>
#include <vector>

#include "../core/constants.h"
#include "../graph/compiled_graph.h"
#include "../graph/graph_desc.h"
#include "../graph/node_registry.h"
#include "../graph/node_types.h"
#include "test_harness.h"

using namespace engine;

namespace {

constexpr int kLookahead240 = 9001;
constexpr int kCounting = 9002;
int g_countingCalls = 0;

// Node uji: menunda N frame dan melaporkannya sebagai latensi.
class LookaheadNode : public Node {
public:
    explicit LookaheadNode(int n) : n_(n), l_(n, 0.0f), r_(n, 0.0f) {}
    int paramCount() const override { return 0; }
    void setParam(int, float) override {}
    void prepare() override {}
    void reset() override {
        std::fill(l_.begin(), l_.end(), 0.0f);
        std::fill(r_.begin(), r_.end(), 0.0f);
        pos_ = 0;
    }
    int latencyFrames() const override { return n_; }
    void process(const StereoIn* in, int, StereoOut out, int frames) override {
        for (int i = 0; i < frames; ++i) {
            const float il = in[0].l[i], ir = in[0].r[i];
            out.l[i] = l_[pos_];
            out.r[i] = r_[pos_];
            l_[pos_] = il;
            r_[pos_] = ir;
            pos_ = (pos_ + 1) % n_;
        }
    }

private:
    int n_;
    std::vector<float> l_, r_;
    int pos_ = 0;
};

// Node uji: meneruskan masukan dan menghitung berapa kali process dipanggil.
class CountingNode : public Node {
public:
    int paramCount() const override { return 0; }
    void setParam(int, float) override {}
    void prepare() override {}
    void reset() override {}
    void process(const StereoIn* in, int, StereoOut out, int frames) override {
        ++g_countingCalls;
        for (int i = 0; i < frames; ++i) {
            const float l = in[0].l[i], r = in[0].r[i];
            out.l[i] = l;
            out.r[i] = r;
        }
    }
};

void ensureTestNodes() {
    static bool done = false;
    if (done) return;
    done = true;
    NodeInfo info;
    info.paramCount = 0;
    info.maxInputs = 1;
    registerNodeType(kLookahead240, info, [] { return std::make_unique<LookaheadNode>(240); });
    registerNodeType(kCounting, info, [] { return std::make_unique<CountingNode>(); });
}

NodeDesc mk(int id, int type, std::vector<float> params = {}, bool bypass = false) {
    NodeDesc n;
    n.id = id;
    n.type = type;
    n.bypass = bypass;
    n.params = params;
    // Parameter yang tidak disebut memakai bawaan (nilainya netral), mis. parameter delay yang ditambahkan di Tahap 3.
    if (const NodeInfo* info = nodeInfo(type))
        for (size_t i = n.params.size(); i < info->defaults.size(); ++i) n.params.push_back(info->defaults[i]);
    return n;
}

struct Stereo {
    std::vector<float> l, r;
    explicit Stereo(size_t n = 0) : l(n, 0.0f), r(n, 0.0f) {}
};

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

// Kosinus (bukan sinus): bernilai amplitudo penuh di sampel pertama, sehingga peralihan bypass
// yang terlalu mendadak menghasilkan lompatan yang terdeteksi.
Stereo cosine(size_t n, float freq, float amp) {
    Stereo s(n);
    for (size_t i = 0; i < n; ++i)
        s.l[i] = s.r[i] = amp * static_cast<float>(std::cos(2.0 * 3.14159265358979 * freq * static_cast<double>(i) / 48000.0));
    return s;
}

Stereo run(CompiledGraph& g, const Stereo& in, int block) {
    Stereo out(in.l.size());
    for (size_t pos = 0; pos < in.l.size(); pos += block) {
        const int n = static_cast<int>(std::min<size_t>(block, in.l.size() - pos));
        g.process(in.l.data() + pos, in.r.data() + pos, out.l.data() + pos, out.r.data() + pos, n);
    }
    return out;
}

bool bitEqual(const std::vector<float>& a, const std::vector<float>& b) {
    return a.size() == b.size() && std::memcmp(a.data(), b.data(), a.size() * sizeof(float)) == 0;
}

std::unique_ptr<CompiledGraph> compileOk(const GraphDesc& d) {
    GraphError err = GraphError::Ok;
    auto g = CompiledGraph::compile(d, &err);
    CHECK(g != nullptr);
    CHECK(err == GraphError::Ok);
    return g;
}

constexpr float kMinus6 = -6.0206f;

}  // namespace

TEST(chain_of_two_gains) {
    GraphDesc d;
    d.nodes = {mk(0, kSource), mk(1, kGain, {kMinus6}), mk(2, kGain, {kMinus6}), mk(3, kOutput)};
    d.edges = {{0, 1, 0}, {1, 2, 0}, {2, 3, 0}};
    auto g = compileOk(d);
    Stereo in = noise(3000, 1);
    Stereo out = run(*g, in, 256);
    for (size_t i = 0; i < in.l.size(); ++i) {
        CHECK_NEAR(out.l[i], 0.25f * in.l[i], 1e-4);
        CHECK_NEAR(out.r[i], 0.25f * in.r[i], 1e-4);
    }
    CHECK_EQ(g->latencyFrames(), 0);
}

TEST(fanout_into_mix) {
    GraphDesc d;
    d.nodes = {mk(0, kSource), mk(1, kGain, {kMinus6}), mk(2, kGain, {0.0f}), mk(3, kMix), mk(4, kOutput)};
    d.edges = {{0, 1, 0}, {0, 2, 0}, {1, 3, 0}, {2, 3, 1}, {3, 4, 0}};
    auto g = compileOk(d);
    Stereo in = noise(2000, 2);
    Stereo out = run(*g, in, 480);
    for (size_t i = 0; i < in.l.size(); ++i) CHECK_NEAR(out.l[i], 1.5f * in.l[i], 1e-4);
}

TEST(latency_compensation_aligns_branches) {
    ensureTestNodes();
    GraphDesc d;
    d.nodes = {mk(0, kSource), mk(1, kLookahead240), mk(2, kMix), mk(3, kOutput)};
    d.edges = {{0, 1, 0}, {1, 2, 0}, {0, 2, 1}, {2, 3, 0}};
    auto g = compileOk(d);
    CHECK_EQ(g->latencyFrames(), 240);
    Stereo in(2000);
    in.l[0] = in.r[0] = 1.0f;
    Stereo out = run(*g, in, 333);
    CHECK_NEAR(out.l[240], 2.0f, 1e-6);
    CHECK_NEAR(out.r[240], 2.0f, 1e-6);
    for (size_t i = 0; i < out.l.size(); ++i)
        if (i != 240) CHECK_NEAR(out.l[i], 0.0f, 1e-6);
}

TEST(latency_adds_along_serial_path) {
    ensureTestNodes();
    GraphDesc d;
    d.nodes = {mk(0, kSource), mk(1, kLookahead240), mk(2, kLookahead240), mk(3, kOutput)};
    d.edges = {{0, 1, 0}, {1, 2, 0}, {2, 3, 0}};
    auto g = compileOk(d);
    CHECK_EQ(g->latencyFrames(), 480);
    Stereo in(1500);
    in.l[0] = in.r[0] = 1.0f;
    Stereo out = run(*g, in, 1024);
    CHECK_NEAR(out.l[480], 1.0f, 1e-6);
}

TEST(unreachable_nodes_are_pruned) {
    ensureTestNodes();
    GraphDesc d;
    d.nodes = {mk(0, kSource), mk(1, kCounting), mk(2, kGain), mk(3, kOutput)};
    d.edges = {{0, 1, 0}, {0, 2, 0}, {2, 3, 0}};  // node 1 tidak menuju Output
    g_countingCalls = 0;
    auto g = compileOk(d);
    Stereo in = noise(1000, 3);
    run(*g, in, 256);
    CHECK_EQ(g_countingCalls, 0);

    // Kontrol positif: node yang menuju Output memang dipanggil.
    GraphDesc e;
    e.nodes = {mk(0, kSource), mk(1, kCounting), mk(2, kOutput)};
    e.edges = {{0, 1, 0}, {1, 2, 0}};
    g_countingCalls = 0;
    auto h = compileOk(e);
    run(*h, in, 256);
    CHECK(g_countingCalls > 0);
}

TEST(output_without_input_is_silent) {
    GraphDesc d;
    d.nodes = {mk(0, kSource), mk(1, kOutput)};
    auto g = compileOk(d);
    Stereo in = noise(1000, 4);
    Stereo out = run(*g, in, 256);
    CHECK(bitEqual(out.l, std::vector<float>(1000, 0.0f)));
    CHECK(bitEqual(out.r, std::vector<float>(1000, 0.0f)));
    CHECK_EQ(g->latencyFrames(), 0);
    CHECK_EQ(g->tailFrames(), 0);
}

TEST(source_straight_to_output_is_bit_exact) {
    GraphDesc d;
    d.nodes = {mk(0, kSource), mk(1, kOutput)};
    d.edges = {{0, 1, 0}};
    auto g = compileOk(d);
    Stereo in = noise(1500, 5);
    Stereo out = run(*g, in, 300);
    CHECK(bitEqual(in.l, out.l));
    CHECK(bitEqual(in.r, out.r));
}

TEST(compile_rejects_invalid_graphs) {
    GraphDesc d;
    d.nodes = {mk(0, kSource), mk(1, kGain), mk(2, kGain), mk(3, kOutput)};
    d.edges = {{1, 2, 0}, {2, 1, 0}};
    GraphError err = GraphError::Ok;
    CHECK(CompiledGraph::compile(d, &err) == nullptr);
    CHECK(err == GraphError::Cycle);
    GraphDesc e;
    e.nodes = {mk(0, kSource)};
    CHECK(CompiledGraph::compile(e, &err) == nullptr);
    CHECK(err == GraphError::NeedOneOutput);
    CHECK(CompiledGraph::compile(e, nullptr) == nullptr);  // err boleh null
}

TEST(bypass_node_passes_input_after_ramp) {
    GraphDesc d;
    d.nodes = {mk(0, kSource), mk(1, kGain, {-60.0f}), mk(2, kOutput)};
    d.edges = {{0, 1, 0}, {1, 2, 0}};
    auto g = compileOk(d);
    // Satu sinyal kontinu: 960 frame pertama dengan Gain -60 dB aktif, lalu bypass dinyalakan.
    const size_t head = 960;
    Stereo all = cosine(head + 4800, 440.0f, 0.5f);
    Stereo a(head), b(4800);
    std::copy(all.l.begin(), all.l.begin() + head, a.l.begin());
    std::copy(all.r.begin(), all.r.begin() + head, a.r.begin());
    std::copy(all.l.begin() + head, all.l.end(), b.l.begin());
    std::copy(all.r.begin() + head, all.r.end(), b.r.begin());
    Stereo before = run(*g, a, 960);
    float peak = 0.0f;
    for (float v : before.l) peak = std::max(peak, std::fabs(v));
    CHECK(peak < 0.001f);
    CHECK(g->setNodeBypass(1, true));
    Stereo out = run(*g, b, 128);
    // Lompatan antar-sampel, termasuk batas antara sebelum dan sesudah bypass dinyalakan.
    float maxStep = std::fabs(out.l[0] - before.l.back());
    for (size_t i = 1; i < out.l.size(); ++i) maxStep = std::max(maxStep, std::fabs(out.l[i] - out.l[i - 1]));
    CHECK(maxStep < 0.04f);
    // Setelah 480 frame ramp, keluaran = masukan persis.
    for (size_t i = 480; i < b.l.size(); ++i) CHECK(out.l[i] == b.l[i]);
    CHECK(!g->setNodeBypass(99, true));  // id tidak ada
    CHECK(!g->setNodeBypass(0, true));   // Source tidak bisa di-bypass
}

TEST(bypass_keeps_latency_alignment) {
    ensureTestNodes();
    GraphDesc d;
    d.nodes = {mk(0, kSource), mk(1, kLookahead240, {}, true), mk(2, kOutput)};
    d.edges = {{0, 1, 0}, {1, 2, 0}};
    auto g = compileOk(d);
    CHECK_EQ(g->latencyFrames(), 240);
    Stereo in(1200);
    in.l[0] = in.r[0] = 1.0f;
    in.l[10] = in.r[10] = 0.5f;
    Stereo out = run(*g, in, 200);
    CHECK_NEAR(out.l[240], 1.0f, 1e-6);
    CHECK_NEAR(out.l[250], 0.5f, 1e-6);
    CHECK_NEAR(out.l[0], 0.0f, 1e-6);
    CHECK_NEAR(out.l[10], 0.0f, 1e-6);
}

TEST(bypass_pitch_hq_keeps_latency_alignment) {
    GraphDesc d;
    d.nodes = {mk(0, kSource), mk(1, kPitchHq, {7.0f}, true), mk(2, kOutput)};
    d.edges = {{0, 1, 0}, {1, 2, 0}};
    auto g = compileOk(d);
    const size_t latency = static_cast<size_t>(g->latencyFrames());
    CHECK(latency > 2000);
    CHECK(g->tailFrames() >= 0);
    Stereo in(latency + 4800);
    in.l[0] = in.r[0] = 1.0f;
    in.l[10] = in.r[10] = 0.5f;
    Stereo out = run(*g, in, 200);
    CHECK_NEAR(out.l[latency], 1.0f, 1e-6);
    CHECK_NEAR(out.l[latency + 10], 0.5f, 1e-6);
    CHECK_NEAR(out.l[0], 0.0f, 1e-6);
}

TEST(graph_is_block_size_invariant) {
    GraphDesc d;
    d.nodes = {mk(0, kSource),
               mk(1, kGain, {-3.0f}),
               mk(2, kDelay, {25.3f, 0.6f, 0.5f}),
               mk(3, kPan, {0.4f}),
               mk(4, kPan, {-0.7f}),
               mk(5, kMix, {1.0f, 0.5f, 1.0f, 1.0f}),
               mk(6, kOutput)};
    d.edges = {{0, 1, 0}, {1, 2, 0}, {2, 3, 0}, {0, 4, 0}, {3, 5, 0}, {4, 5, 1}, {5, 6, 0}};
    Stereo in = noise(5000, 9);
    Stereo ref;
    bool first = true;
    for (int block : {1, 7, 480, 1024}) {
        auto g = compileOk(d);
        g->setParam(1, 0, -9.0f);  // ramp berjalan identik di semua ukuran blok
        g->setNodeBypass(4, true);
        Stereo out = run(*g, in, block);
        if (first) {
            ref = out;
            first = false;
        } else {
            CHECK(bitEqual(ref.l, out.l));
            CHECK(bitEqual(ref.r, out.r));
        }
    }
}

TEST(process_handles_frames_above_max_block) {
    GraphDesc d;
    d.nodes = {mk(0, kSource), mk(1, kGain, {kMinus6}), mk(2, kOutput)};
    d.edges = {{0, 1, 0}, {1, 2, 0}};
    auto g = compileOk(d);
    Stereo in = noise(5000, 11);
    Stereo big = run(*g, in, 5000);  // satu panggilan 5000 frame
    auto h = compileOk(d);
    Stereo small = run(*h, in, 100);
    CHECK(bitEqual(big.l, small.l));
}

TEST(set_param_changes_output_and_rejects_bad_ids) {
    GraphDesc d;
    d.nodes = {mk(0, kSource), mk(1, kGain), mk(2, kOutput)};
    d.edges = {{0, 1, 0}, {1, 2, 0}};
    auto g = compileOk(d);
    CHECK(g->setParam(1, 0, kMinus6));
    CHECK(!g->setParam(42, 0, 0.0f));
    CHECK(!g->setParam(0, 0, 0.0f));  // Source tidak punya parameter
    Stereo in(2000);
    for (auto& v : in.l) v = 1.0f;
    Stereo out = run(*g, in, 256);
    CHECK_NEAR(out.l[1999], 0.5f, 1e-4);
}

TEST(tail_frames_sums_serial_path_and_takes_longest_branch) {
    GraphDesc d;
    d.nodes = {mk(0, kSource), mk(1, kDelay, {10.0f, 0.5f, 0.5f}), mk(2, kDelay, {10.0f, 0.5f, 0.5f}), mk(3, kOutput)};
    d.edges = {{0, 1, 0}, {1, 2, 0}, {2, 3, 0}};
    auto g = compileOk(d);
    CHECK_EQ(g->tailFrames(), 7680 + 7680);

    GraphDesc p;
    p.nodes = {mk(0, kSource), mk(1, kDelay, {10.0f, 0.5f, 0.5f}), mk(2, kDelay, {10.0f, 0.0f, 0.5f}), mk(3, kMix), mk(4, kOutput)};
    p.edges = {{0, 1, 0}, {0, 2, 0}, {1, 3, 0}, {2, 3, 1}, {3, 4, 0}};
    auto h = compileOk(p);
    CHECK_EQ(h->tailFrames(), 7680);  // cabang terpanjang, bukan jumlah paralel
}

// Sampel rusak dari berkas sumber (NaN atau tak hingga) tidak boleh mematikan node sampai di-reset.
TEST(non_finite_source_samples_do_not_poison_the_graph) {
    GraphDesc d;
    d.nodes = {mk(0, kSource), mk(1, kReverb), mk(2, kOutput)};
    d.edges = {{0, 1, 0}, {1, 2, 0}};
    auto g = compileOk(d);
    Stereo in = noise(48000, 5);
    in.l[100] = std::numeric_limits<float>::quiet_NaN();
    in.r[200] = std::numeric_limits<float>::infinity();
    const Stereo out = run(*g, in, 256);
    bool finite = true;
    for (size_t i = 0; i < out.l.size(); ++i) finite = finite && std::isfinite(out.l[i]) && std::isfinite(out.r[i]);
    CHECK(finite);
    CHECK(std::fabs(out.l[40000]) + std::fabs(out.r[40000]) > 0.0f);
}
