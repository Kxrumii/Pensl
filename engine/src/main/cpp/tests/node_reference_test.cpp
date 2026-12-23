// Acuan keluaran node bertunda sebelum dioptimalkan: energi dan beberapa sampel, termasuk saat waktu tunda diubah.
#include <cstdio>
#include <vector>

#include "node_test_util.h"
#include "test_harness.h"

using namespace engine;

namespace {

struct Ref {
    double energy = 0;
    std::vector<float> samples;
};

// Derau 0,75 detik, ubah parameter `index` ke `value`, lalu derau 0,75 detik lagi.
Ref capture(int type, const std::vector<float>& params, int index, float value) {
    auto node = nodetest::make(type, params);
    const auto first = nodetest::run(*node, nodetest::noise(36000, 0.25f, 11));
    node->setParam(index, value);
    const auto second = nodetest::run(*node, nodetest::noise(36000, 0.25f, 23));
    Ref r;
    for (const auto* buf : {&first, &second}) {
        for (size_t i = 0; i < buf->size(); ++i) r.energy += static_cast<double>(buf->l[i]) * buf->l[i] + static_cast<double>(buf->r[i]) * buf->r[i];
        for (size_t i = 4999; i < buf->size(); i += 5000) r.samples.push_back(buf->l[i]);
        r.samples.push_back(buf->r[960]);  // di tengah crossfade pada paruh kedua
    }
    return r;
}

void check(const char* name, const Ref& r, double energy, const std::vector<float>& samples) {
    if (samples.empty()) {
        std::printf("REF %s energy=%.17g\n", name, r.energy);
        for (float v : r.samples) std::printf("%.9gf,", v);
        std::printf("\n");
        CHECK(samples.size() > 0);
        return;
    }
    CHECK_NEAR(r.energy, energy, energy * 1e-6);
    CHECK_EQ(r.samples.size(), samples.size());
    for (size_t i = 0; i < samples.size() && i < r.samples.size(); ++i) CHECK_NEAR(r.samples[i], samples[i], 1e-6);
}

}  // namespace

TEST(doubler_output_matches_reference) {
    check("doubler", capture(kDoubler, {25, 8, 0.5f, 1}, 0, 45), 1234.9364470725484,
          {0.0223181807f,0.0904623121f,0.133192554f,-0.0924574584f,0.00487678871f,0.155464262f,-0.0560832173f,0.0326683372f,-0.0190959051f,-0.0107109472f,0.106473364f,0.0813208669f,-0.0116017498f,-0.107922904f,0.000283248723f,-0.0839288235f});
}

TEST(chorus_default_is_unchanged) {
    check("chorus", capture(kChorus, {0.8f, 4, 0.5f, 1}, 1, 8.0f), 1005.4821611964966,
          {0.0723404959f,-0.0449121967f,0.0409175009f,0.00254195184f,0.0462916419f,0.16130048f,0.0246099979f,-0.0159182027f,0.0303670391f,0.0131119583f,0.101653077f,0.121475413f,0.0134586673f,-0.0760604292f,0.0336425044f,0.0298163518f});
}

TEST(saturation_type_zero_is_unchanged) {
    check("saturation", capture(kSaturation, {12, 8000, 0, 0.8f}, 0, 24), 3538.6366088937157,
          {0.112511247f,0.0490341522f,0.191119939f,-0.13772805f,0.0476508364f,0.137436375f,-0.115520567f,0.144072369f,-0.156280994f,0.159837514f,0.0928729624f,0.122132719f,0.0855408609f,-0.142773271f,0.163692802f,-0.165434107f});
}

TEST(reverb_output_matches_reference) {
    check("reverb", capture(kReverb, {0.5f, 2, 0.5f, 20, 1, 0.25f, 20, 20000, 0}, 3, 80), 1812.8429368344014,
          {0.0137819089f,-0.00257441401f,0.191188782f,-0.0606867522f,0.00737669365f,0.129395217f,-0.0448760986f,0.0490025058f,-0.0532515943f,0.0271791853f,0.0124217495f,0.181963965f,-0.00200882182f,-0.112941712f,0.0930778086f,-0.093233943f});
}

TEST(delay_output_matches_reference) {
    check("delay", capture(kDelay, {300, 0.35f, 0.3f, 0, 20, 20000, 0}, 0, 120), 1707.8797465961916,
          {0.0162196215f,0.0188085083f,0.0932672098f,-0.0182064138f,0.0461849459f,0.16000241f,-0.0891495645f,0.0457356721f,0.0463432595f,-0.0433608107f,0.170594841f,0.0683146715f,0.0830169767f,-0.140072659f,0.10546913f,-0.0392912552f});
}

TEST(reverb_wet_band_switching_on_does_not_click) {
    auto node = nodetest::make(kReverb, {0.5f, 2, 0.5f, 20, 1, 1.0f, 20, 20000, 0});
    const auto first = nodetest::run(*node, nodetest::sine(24000, 220, 0.3f));
    node->setParam(6, 400.0f);
    node->setParam(7, 3000.0f);
    const auto second = nodetest::run(*node, nodetest::sine(24000, 220, 0.3f));
    float before = 0.0f, after = 0.0f;
    for (size_t i = 12001; i < first.size(); ++i) before = std::max(before, std::fabs(first.l[i] - first.l[i - 1]));
    after = std::fabs(second.l[0] - first.l[first.size() - 1]);
    for (size_t i = 1; i < 2400; ++i) after = std::max(after, std::fabs(second.l[i] - second.l[i - 1]));
    CHECK(after <= 1.5f * before);
}

TEST(shimmer_output_matches_reference) {
    check("shimmer", capture(kShimmer, {0.7f, 4, 0.4f, 0.4f, 2, 0.35f, 0, 0}, 3, 0.8f), 1520.351663617635,
          {0.0435392112f,0.0610281155f,0.232910275f,-0.087426044f,0.0442106575f,0.175404146f,0.106716581f,0.0424688384f,0.00558149442f,-0.0470110252f,0.0361342132f,0.12583898f,0.0364655033f,-0.0782275051f,0.110045239f,-0.0483587757f});
}
