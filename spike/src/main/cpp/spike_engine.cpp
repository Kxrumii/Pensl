// SPIKE sekali pakai: graf efek real-time di atas Oboe untuk mengukur beban CPU, underrun, dan latensi di HP.
// Kualitas suara BELUM menjadi tujuan di sini; algoritmanya sengaja yang paling sederhana.
#include <jni.h>
#include "signalsmith-stretch.h"
#include <oboe/Oboe.h>
#include <android/log.h>

#include <algorithm>
#include <atomic>
#include <chrono>
#include <cmath>
#include <cstdint>
#include <cstdio>
#include <memory>
#include <vector>

#if defined(__x86_64__) || defined(__i386__)
#include <xmmintrin.h>
#endif

#define LOG_TAG "SpikeEngine"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)

namespace {

constexpr float kPi = 3.14159265358979f;
constexpr float kTwoPi = 6.28318530717959f;
constexpr int kMaxBlock = 1024;

// Tanpa ini, ekor reverb yang meluruh jadi denormal dan CPU melonjak di arm64.
void enableFlushToZero() {
#if defined(__aarch64__)
    uint64_t fpcr;
    asm volatile("mrs %0, fpcr" : "=r"(fpcr));
    fpcr |= (1ull << 24);
    asm volatile("msr fpcr, %0" ::"r"(fpcr));
#elif defined(__x86_64__) || defined(__i386__)
    _mm_setcsr(_mm_getcsr() | 0x8040);
#endif
}

bool g_fast = false;     // varian dioptimasi: sin/tanh aproksimasi
float g_shimmerFb = 0.38f;  // umpan balik shimmer; bit 8..15 flags = hitungan per seratus
bool g_stretch = false;  // shimmer memakai Signalsmith Stretch, bukan pitch granular

// sin(pi * x) untuk x di [-1, 1] dengan parabola + koreksi (galat < 0,1%).
inline float parabolaSin(float x) {
    float y = 4.0f * x * (1.0f - std::fabs(x));
    return 0.225f * (y * std::fabs(y) - y) + y;
}
// sin(2*pi*p), p dalam putaran (bebas rentang).
inline float sinT(float p) {
    if (!g_fast) return std::sin(kTwoPi * p);
    p -= std::floor(p);
    float x = 2.0f * p;
    if (x > 1.0f) x -= 2.0f;
    return parabolaSin(x);
}
// sin(pi * p) untuk p di [0, 1].
inline float sinHalf(float p) { return g_fast ? parabolaSin(p) : std::sin(kPi * p); }
inline float tanhF(float x) {
    if (!g_fast) return std::tanh(x);
    if (x > 3.0f) return 1.0f;
    if (x < -3.0f) return -1.0f;
    float x2 = x * x;
    return x * (27.0f + x2) / (27.0f + 9.0f * x2);
}

struct DelayLine {
    std::vector<float> buf;
    int mask = 0;
    int w = 0;

    void init(int minSize) {
        int s = 1;
        while (s < minSize + 4) s <<= 1;
        buf.assign(s, 0.0f);
        mask = s - 1;
        w = 0;
    }
    inline void push(float x) {
        buf[w] = x;
        w = (w + 1) & mask;
    }
    // d = 0 mengembalikan sampel terbaru. Interpolasi linear.
    inline float read(float d) const {
        float pos = static_cast<float>(w - 1) - d;
        int i0 = static_cast<int>(std::floor(pos));
        float frac = pos - static_cast<float>(i0);
        float a = buf[i0 & mask];
        float b = buf[(i0 + 1) & mask];
        return a + (b - a) * frac;
    }
};

struct Node {
    virtual ~Node() = default;
    virtual void init(float sr) = 0;
    virtual void process(float* l, float* r, int n) = 0;
    virtual int count() const { return 1; }
};

// Chorus dan doubler: delay termodulasi LFO, beberapa suara.
struct Chorus : Node {
    int voices;
    float base, depth, rate, mix;
    float sr = 48000.0f, phase = 0.0f;
    DelayLine dl[2];

    Chorus(int v, float b, float d, float r, float m) : voices(v), base(b), depth(d), rate(r), mix(m) {}
    void init(float s) override {
        sr = s;
        for (auto& d : dl) d.init(static_cast<int>((base + depth) * sr) + 8);
    }
    void process(float* l, float* r, int n) override {
        const float inc = rate / sr;
        for (int i = 0; i < n; ++i) {
            dl[0].push(l[i]);
            dl[1].push(r[i]);
            float wl = 0.0f, wr = 0.0f;
            for (int v = 0; v < voices; ++v) {
                float p = phase + static_cast<float>(v) / static_cast<float>(voices);
                wl += dl[0].read((base + depth * sinT(p)) * sr);
                wr += dl[1].read((base + depth * sinT(p + 0.25f)) * sr);
            }
            wl /= static_cast<float>(voices);
            wr /= static_cast<float>(voices);
            l[i] = l[i] * (1.0f - mix * 0.5f) + wl * mix;
            r[i] = r[i] * (1.0f - mix * 0.5f) + wr * mix;
            phase += inc;
            if (phase >= 1.0f) phase -= 1.0f;
        }
    }
};

// Delay ping-pong dengan filter low-pass di jalur umpan balik.
struct PingPongDelay : Node {
    float time = 0.32f, feedback = 0.38f, mix = 0.3f, damp = 0.45f;
    float sr = 48000.0f, lpL = 0.0f, lpR = 0.0f;
    DelayLine dl[2];

    void init(float s) override {
        sr = s;
        for (auto& d : dl) d.init(static_cast<int>(time * sr) + 8);
    }
    void process(float* l, float* r, int n) override {
        const float d = time * sr;
        for (int i = 0; i < n; ++i) {
            float el = dl[0].read(d - 1.0f);
            float er = dl[1].read(d - 1.0f);
            lpL += (el - lpL) * (1.0f - damp);
            lpR += (er - lpR) * (1.0f - damp);
            dl[0].push(l[i] + lpR * feedback);  // silang antar kanal
            dl[1].push(r[i] + lpL * feedback);
            l[i] += el * mix;
            r[i] += er * mix;
        }
    }
};

// Saturasi hanya pada sinyal wet.
struct Saturation : Node {
    float drive = 2.5f, mix = 0.35f;
    void init(float) override {}
    void process(float* l, float* r, int n) override {
        const float comp = 1.0f / std::tanh(drive);
        for (int i = 0; i < n; ++i) {
            float wl = tanhF(l[i] * drive) * comp;
            float wr = tanhF(r[i] * drive) * comp;
            l[i] += (wl - l[i]) * mix;
            r[i] += (wr - r[i]) * mix;
        }
    }
};

// Low-pass SVF (TPT) dengan cutoff disapu LFO.
struct SweepFilter : Node {
    float sr = 48000.0f, phase = 0.0f, rate = 0.18f, q = 0.9f;
    float ic1[2] = {0, 0}, ic2[2] = {0, 0};
    void init(float s) override { sr = s; }
    void process(float* l, float* r, int n) override {
        float* ch[2] = {l, r};
        for (int start = 0; start < n; start += 32) {
            int len = std::min(32, n - start);
            float fc = 700.0f * std::pow(8.0f, 0.5f + 0.5f * std::sin(kTwoPi * phase));  // 700 Hz .. 5,6 kHz
            float g = std::tan(kPi * std::min(fc, sr * 0.45f) / sr);
            float k = 1.0f / q;
            float a1 = 1.0f / (1.0f + g * (g + k));
            float a2 = g * a1;
            float a3 = g * a2;
            for (int c = 0; c < 2; ++c) {
                for (int i = start; i < start + len; ++i) {
                    float v3 = ch[c][i] - ic2[c];
                    float v1 = a1 * ic1[c] + a2 * v3;
                    float v2 = ic2[c] + a2 * ic1[c] + a3 * v3;
                    ic1[c] = 2.0f * v1 - ic1[c];
                    ic2[c] = 2.0f * v2 - ic2[c];
                    ch[c][i] = v2;
                }
            }
            phase += rate * static_cast<float>(len) / sr;
            if (phase >= 1.0f) phase -= 1.0f;
        }
    }
};

// Pitch shifter granular: dua tap pada delay line dengan jendela sin^2.
struct GranularPitch {
    DelayLine dl;
    float win = 2880.0f, phase = 0.0f;
    void init(float sr) {
        win = 0.06f * sr;
        dl.init(static_cast<int>(win) + 8);
    }
    inline float process(float x, float ratio) {
        dl.push(x);
        float p0 = phase, p1 = phase + 0.5f;
        if (p1 >= 1.0f) p1 -= 1.0f;
        float s0 = sinHalf(p0), s1 = sinHalf(p1);
        float y = dl.read(p0 * win) * s0 * s0 + dl.read(p1 * win) * s1 * s1;
        phase += (1.0f - ratio) / win;
        phase -= std::floor(phase);
        return y;
    }
};

// Reverb FDN 8 jalur dengan matriks Hadamard.
struct Fdn {
    static constexpr int N = 8;
    std::vector<float> line[N];
    int len[N], pos[N];
    float gain[N], lp[N];
    float damp = 0.32f;

    void init(float sr, float t60) {
        static const int base[N] = {1447, 1637, 1873, 2053, 2311, 2531, 2767, 3011};
        for (int i = 0; i < N; ++i) {
            len[i] = static_cast<int>(base[i] * sr / 48000.0f);
            line[i].assign(len[i], 0.0f);
            pos[i] = 0;
            lp[i] = 0.0f;
            gain[i] = std::pow(10.0f, -3.0f * static_cast<float>(len[i]) / (sr * t60));
        }
    }
    inline void tick(float in, float& outL, float& outR) {
        float y[N];
        for (int i = 0; i < N; ++i) {
            float v = line[i][pos[i]];
            lp[i] += (v - lp[i]) * (1.0f - damp);
            y[i] = lp[i];
        }
        outL = (y[0] + y[2] + y[4] + y[6]) * 0.5f;
        outR = (y[1] + y[3] + y[5] + y[7]) * 0.5f;
        // Walsh-Hadamard cepat, dinormalisasi 1/sqrt(8).
        for (int h = 1; h < N; h <<= 1) {
            for (int i = 0; i < N; i += h << 1) {
                for (int j = i; j < i + h; ++j) {
                    float a = y[j], b = y[j + h];
                    y[j] = a + b;
                    y[j + h] = a - b;
                }
            }
        }
        const float norm = 0.35355339f;
        for (int i = 0; i < N; ++i) {
            line[i][pos[i]] = in * 0.25f + y[i] * norm * gain[i];
            if (++pos[i] >= len[i]) pos[i] = 0;
        }
    }
};

struct Reverb : Node {
    float mix = 0.28f, t60 = 3.2f;
    Fdn fdn;
    void init(float sr) override { fdn.init(sr, t60); }
    void process(float* l, float* r, int n) override {
        for (int i = 0; i < n; ++i) {
            float wl, wr;
            fdn.tick((l[i] + r[i]) * 0.5f, wl, wr);
            l[i] += wl * mix;
            r[i] += wr * mix;
        }
    }
};

// Shimmer: reverb dengan pitch +1 oktaf (atau -1) di jalur umpan balik.
// Mode granular memproses per sampel; mode Signalsmith memproses per blok (umpan balik tertunda satu blok).
struct Shimmer : Node {
    float ratio, mix = 0.35f, feedback = 0.38f, t60 = 4.0f;
    Fdn fdn;
    GranularPitch pitch;
    signalsmith::stretch::SignalsmithStretch<float> stretch;
    bool useStretch = false;
    float last = 0.0f;
    std::vector<float> wet, fb;
    explicit Shimmer(float r) : ratio(r) {}
    void init(float sr) override {
        feedback = g_shimmerFb;
        fdn.init(sr, t60);
        pitch.init(sr);
        useStretch = g_stretch;
        if (useStretch) {
            stretch.presetCheaper(1, sr);
            stretch.setTransposeFactor(ratio);
            wet.assign(kMaxBlock, 0.0f);
            fb.assign(kMaxBlock, 0.0f);
        }
    }
    void process(float* l, float* r, int n) override {
        if (!useStretch) {
            for (int i = 0; i < n; ++i) {
                float in = (l[i] + r[i]) * 0.5f + feedback * last;
                float wl, wr;
                fdn.tick(in, wl, wr);
                last = tanhF(pitch.process((wl + wr) * 0.5f, ratio));
                l[i] += wl * mix;
                r[i] += wr * mix;
            }
            return;
        }
        for (int i = 0; i < n; ++i) {
            float in = (l[i] + r[i]) * 0.5f + feedback * fb[i];
            float wl, wr;
            fdn.tick(in, wl, wr);
            wet[i] = (wl + wr) * 0.5f;
            l[i] += wl * mix;
            r[i] += wr * mix;
        }
        float* ip[1] = {wet.data()};
        float* op[1] = {fb.data()};
        stretch.process(ip, n, op, n);
        for (int i = 0; i < n; ++i) fb[i] = tanhF(fb[i]);
    }
};

struct Limiter : Node {
    float env = 0.0f, rel = 0.0f, thr = 0.89f;
    void init(float sr) override { rel = std::exp(-1.0f / (0.12f * sr)); }
    void process(float* l, float* r, int n) override {
        for (int i = 0; i < n; ++i) {
            float peak = std::max(std::fabs(l[i]), std::fabs(r[i]));
            env = peak > env ? peak : peak + (env - peak) * rel;
            float g = env > thr ? thr / env : 1.0f;
            l[i] *= g;
            r[i] *= g;
        }
    }
};

// Dua cabang paralel dari input yang sama, lalu dijumlahkan (uji topologi bercabang).
struct Parallel : Node {
    std::vector<std::unique_ptr<Node>> a, b;
    std::vector<float> al, ar, bl, br;
    void init(float sr) override {
        for (auto& n : a) n->init(sr);
        for (auto& n : b) n->init(sr);
        al.assign(kMaxBlock, 0.0f); ar = al; bl = al; br = al;
    }
    void process(float* l, float* r, int n) override {
        std::copy(l, l + n, al.begin()); std::copy(r, r + n, ar.begin());
        std::copy(l, l + n, bl.begin()); std::copy(r, r + n, br.begin());
        for (auto& x : a) x->process(al.data(), ar.data(), n);
        for (auto& x : b) x->process(bl.data(), br.data(), n);
        for (int i = 0; i < n; ++i) {
            l[i] = (al[i] + bl[i]) * 0.5f;
            r[i] = (ar[i] + br[i]) * 0.5f;
        }
    }
    int count() const override {
        int c = 1;
        for (auto& n : a) c += n->count();
        for (auto& n : b) c += n->count();
        return c;
    }
};

// Sumber uji: arpeggio saw yang dilembutkan, supaya reverb dan chorus punya bahan.
struct Source {
    float sr = 48000.0f, t = 0.0f, ph[3] = {0, 0, 0}, lp = 0.0f;
    int note = 0;
    void init(float s) { sr = s; }
    void render(float* l, float* r, int n) {
        static const float freqs[8] = {220.0f, 277.18f, 329.63f, 440.0f, 329.63f, 277.18f, 246.94f, 329.63f};
        for (int i = 0; i < n; ++i) {
            float f = freqs[note & 7];
            float env = std::exp(-3.2f * t);
            float s = 0.0f;
            const float det[3] = {1.0f, 1.004f, 0.996f};
            for (int k = 0; k < 3; ++k) {
                ph[k] += f * det[k] / sr;
                ph[k] -= std::floor(ph[k]);
                s += (ph[k] * 2.0f - 1.0f) * 0.33f;
            }
            lp += (s - lp) * 0.22f;
            float v = lp * env * 0.5f;
            l[i] = v;
            r[i] = v;
            t += 1.0f / sr;
            if (t >= 0.5f) { t = 0.0f; ++note; }
        }
    }
};

std::unique_ptr<Node> makeBranchA() {
    auto p = std::make_unique<Parallel>();
    p->a.push_back(std::make_unique<Chorus>(3, 0.016f, 0.004f, 0.35f, 0.5f));
    p->a.push_back(std::make_unique<Shimmer>(2.0f));
    p->b.push_back(std::make_unique<Chorus>(2, 0.030f, 0.0015f, 0.9f, 0.6f));  // doubler
    p->b.push_back(std::make_unique<PingPongDelay>());
    p->b.push_back(std::make_unique<SweepFilter>());
    return p;
}

// Satu "set" graf = 9 node efek + 1 pencabangan. repeat > 1 menyusun set secara seri sebagai uji beban.
void buildGraph(std::vector<std::unique_ptr<Node>>& chain, int repeat) {
    for (int r = 0; r < repeat; ++r) {
        chain.push_back(makeBranchA());
        chain.push_back(std::make_unique<Saturation>());
        chain.push_back(std::make_unique<Reverb>());
        chain.push_back(std::make_unique<Limiter>());
    }
}

class Engine : public oboe::AudioStreamDataCallback,
               public oboe::AudioStreamErrorCallback,
               public std::enable_shared_from_this<Engine> {
public:
    bool start(int repeat, int burstMult, int flags) {
        g_fast = (flags & 2) != 0;
        g_stretch = (flags & 4) != 0;
        oboe::AudioStreamBuilder b;
        b.setDirection(oboe::Direction::Output)
            ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
            ->setSharingMode(oboe::SharingMode::Exclusive)
            ->setFormat(oboe::AudioFormat::Float)
            ->setChannelCount(oboe::ChannelCount::Stereo)
            ->setUsage(oboe::Usage::Media)
            ->setDataCallback(shared_from_this())
            ->setErrorCallback(shared_from_this());
        oboe::Result res = b.openStream(stream_);
        if (res != oboe::Result::OK) {
            LOGI("openStream gagal: %s", oboe::convertToText(res));
            return false;
        }
        const float sr = static_cast<float>(stream_->getSampleRate());
        sr_ = sr;
        source_.init(sr);
        buildGraph(chain_, std::max(1, repeat));
        nodeCount_ = 0;
        for (auto& n : chain_) { n->init(sr); nodeCount_ += n->count(); }
        stream_->setBufferSizeInFrames(stream_->getFramesPerBurst() * std::max(1, burstMult));
        stream_->setPerformanceHintEnabled((flags & 1) != 0);
        avgUs_ = 0.0f;
        avg_ = 0.0f; max_ = 0.0f; misses_ = 0; callbacks_ = 0;
        res = stream_->requestStart();
        if (res != oboe::Result::OK) {
            LOGI("requestStart gagal: %s", oboe::convertToText(res));
            return false;
        }
        return true;
    }

    void stop() {
        if (stream_) {
            stream_->stop();
            stream_->close();
            stream_.reset();
        }
        chain_.clear();
    }

    // [avgLoad, maxLoad, xruns, latencyMs, burst, bufferFrames, sampleRate, misses, perfMode, sharing, nodes, api, avgUs]
    void stats(float* out) {
        out[0] = avg_.load();
        out[1] = max_.exchange(0.0f);
        int xr = 0;
        double lat = 0.0;
        if (stream_) {
            auto x = stream_->getXRunCount();
            if (x) xr = x.value();
            auto l = stream_->calculateLatencyMillis();
            if (l) lat = l.value();
            out[4] = static_cast<float>(stream_->getFramesPerBurst());
            out[5] = static_cast<float>(stream_->getBufferSizeInFrames());
            out[6] = static_cast<float>(stream_->getSampleRate());
            out[8] = static_cast<float>(static_cast<int>(stream_->getPerformanceMode()));
            out[9] = static_cast<float>(static_cast<int>(stream_->getSharingMode()));
            out[11] = static_cast<float>(static_cast<int>(stream_->getAudioApi()));
        }
        out[2] = static_cast<float>(xr);
        out[3] = static_cast<float>(lat);
        out[7] = static_cast<float>(misses_.load());
        out[10] = static_cast<float>(nodeCount_);
        out[12] = avgUs_.load();
    }

    oboe::DataCallbackResult onAudioReady(oboe::AudioStream*, void* audioData, int32_t numFrames) override {
        if (!ftz_) { enableFlushToZero(); ftz_ = true; }
        auto t0 = std::chrono::steady_clock::now();
        float* out = static_cast<float*>(audioData);
        int done = 0;
        while (done < numFrames) {
            int n = std::min(kMaxBlock, numFrames - done);
            source_.render(l_, r_, n);
            for (auto& node : chain_) node->process(l_, r_, n);
            for (int i = 0; i < n; ++i) {
                out[(done + i) * 2] = l_[i];
                out[(done + i) * 2 + 1] = r_[i];
            }
            done += n;
        }
        auto t1 = std::chrono::steady_clock::now();
        float dt = std::chrono::duration<float>(t1 - t0).count();
        float budget = static_cast<float>(numFrames) / sr_;
        float load = dt / budget;
        float us = dt * 1e6f;
        avgUs_.store(callbacks_ == 0 ? us : avgUs_.load() + (us - avgUs_.load()) * 0.02f);
        float a = avg_.load();
        avg_.store(callbacks_++ == 0 ? load : a + (load - a) * 0.02f);
        if (load > max_.load()) max_.store(load);
        if (load > 1.0f) misses_.fetch_add(1);
        return oboe::DataCallbackResult::Continue;
    }

    void onErrorAfterClose(oboe::AudioStream*, oboe::Result error) override {
        LOGI("stream error: %s", oboe::convertToText(error));
    }

private:
    std::shared_ptr<oboe::AudioStream> stream_;
    std::vector<std::unique_ptr<Node>> chain_;
    Source source_;
    float l_[kMaxBlock], r_[kMaxBlock];
    float sr_ = 48000.0f;
    bool ftz_ = false;
    int nodeCount_ = 0;
    int callbacks_ = 0;
    std::atomic<float> avg_{0.0f}, max_{0.0f}, avgUs_{0.0f};
    std::atomic<int> misses_{0};
};

std::shared_ptr<Engine> g_engine;

// Render offline (untuk didengarkan): sumber uji lewat graf yang sama, lalu ekor 3 detik. repeat = 0 berarti kering.
bool renderWav(const char* path, int repeat, int flags, float seconds) {
    g_fast = (flags & 2) != 0;
    g_stretch = (flags & 4) != 0;
    g_shimmerFb = ((flags >> 8) & 0xFF) != 0 ? static_cast<float>((flags >> 8) & 0xFF) / 100.0f : 0.38f;
    const float sr = 48000.0f;
    Source src;
    src.init(sr);
    std::vector<std::unique_ptr<Node>> chain;
    if (repeat > 0) buildGraph(chain, repeat);
    for (auto& n : chain) n->init(sr);
    FILE* f = fopen(path, "wb");
    if (!f) return false;
    const uint32_t totalFrames = static_cast<uint32_t>((seconds + 3.0f) * sr);
    const uint32_t srcFrames = static_cast<uint32_t>(seconds * sr);
    auto w32 = [&](uint32_t v) { fwrite(&v, 4, 1, f); };
    auto w16 = [&](uint16_t v) { fwrite(&v, 2, 1, f); };
    fwrite("RIFF", 1, 4, f); w32(36 + totalFrames * 4); fwrite("WAVEfmt ", 1, 8, f);
    w32(16); w16(1); w16(2); w32(48000); w32(48000 * 4); w16(4); w16(16);
    fwrite("data", 1, 4, f); w32(totalFrames * 4);
    float l[256], r[256];
    int16_t pcm[512];
    for (uint32_t done = 0; done < totalFrames; done += 256) {
        int n = static_cast<int>(std::min<uint32_t>(256, totalFrames - done));
        if (done < srcFrames) src.render(l, r, n); else { std::fill(l, l + n, 0.0f); std::fill(r, r + n, 0.0f); }
        for (auto& node : chain) node->process(l, r, n);
        for (int i = 0; i < n; ++i) {
            pcm[i * 2] = static_cast<int16_t>(std::clamp(l[i], -1.0f, 1.0f) * 32767.0f);
            pcm[i * 2 + 1] = static_cast<int16_t>(std::clamp(r[i], -1.0f, 1.0f) * 32767.0f);
        }
        fwrite(pcm, 2, n * 2, f);
    }
    fclose(f);
    return true;
}

}  // namespace

extern "C" {

JNIEXPORT jboolean JNICALL Java_id_voca_spike_NativeSpike_start(JNIEnv*, jobject, jint repeat, jint burstMult, jint flags) {
    if (g_engine) { g_engine->stop(); g_engine.reset(); }
    g_engine = std::make_shared<Engine>();
    if (!g_engine->start(repeat, burstMult, flags)) {
        g_engine->stop();
        g_engine.reset();
        return JNI_FALSE;
    }
    return JNI_TRUE;
}

JNIEXPORT jboolean JNICALL Java_id_voca_spike_NativeSpike_render(JNIEnv* env, jobject, jstring path, jint repeat, jint flags, jfloat seconds) {
    const char* p = env->GetStringUTFChars(path, nullptr);
    bool ok = renderWav(p, repeat, flags, seconds);
    env->ReleaseStringUTFChars(path, p);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL Java_id_voca_spike_NativeSpike_stop(JNIEnv*, jobject) {
    if (g_engine) { g_engine->stop(); g_engine.reset(); }
}

JNIEXPORT jfloatArray JNICALL Java_id_voca_spike_NativeSpike_stats(JNIEnv* env, jobject) {
    float v[13] = {0};
    if (g_engine) g_engine->stats(v);
    jfloatArray arr = env->NewFloatArray(13);
    env->SetFloatArrayRegion(arr, 0, 13, v);
    return arr;
}

}  // extern "C"
