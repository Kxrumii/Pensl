// Jembatan JNI untuk id.voca.engine.NativeEngine. Aturan:
//  - tanpa panggilan balik dari thread native ke JVM;
//  - pengecualian C++ tidak boleh lolos: setiap fungsi dibungkus try/catch dan mengembalikan kode galat;
//  - semua handle (Long) adalah pointer; pemanggil Kotlin menyerialisasi panggilan kontrol dengan satu kunci.
#include <jni.h>

#include <atomic>
#include <cstring>
#include <memory>
#include <string>
#include <vector>

#include "analysis/analyzer.h"
#include "dsp/resampler.h"
#include "engine/engine_core.h"
#include "graph/graph_desc.h"
#include "graph/node_registry.h"
#include "io/chunked_file_source.h"
#include "io/oboe_output.h"
#include "offline/master.h"
#include "offline/offline_renderer.h"
#include "offline/wav_float_sink.h"

using namespace engine;

namespace {

struct EngineHandle {
    EngineCore core;
    OboeOutput output;
    std::string lastError;
    EngineHandle() {
        // Pratinjau memakai graf pertama langsung aktif, sama dengan render offline, supaya hasilnya identik bit.
        core.setFirstGraphImmediate(true);
    }
};

struct RenderJob {
    GraphDesc graph;
    std::string source, output;
    RenderOptions options;
    std::atomic<bool> cancel{false};
    std::atomic<float> progress{0.0f};
    std::atomic<int64_t> frames{0};
    std::string message;
};

constexpr jint kRenderOk = 0, kRenderCancelled = 1, kRenderIoError = 2, kRenderBadInput = 3, kRenderCrash = 4;
constexpr jint kBadHandle = 98, kUnknownFailure = 99;

struct ResamplerHandle {
    Resampler resampler;
    int channels;
    std::vector<float> in, out;
    ResamplerHandle(int inRate, int outRate, int ch) : resampler(inRate, outRate, ch), channels(ch) {}
};

jfloatArray toFloatArray(JNIEnv* env, const std::vector<float>& v) {
    jfloatArray out = env->NewFloatArray(static_cast<jsize>(v.size()));
    if (out != nullptr && !v.empty()) env->SetFloatArrayRegion(out, 0, static_cast<jsize>(v.size()), v.data());
    return out;
}

EngineHandle* eng(jlong h) { return reinterpret_cast<EngineHandle*>(h); }
RenderJob* job(jlong h) { return reinterpret_cast<RenderJob*>(h); }

std::string toStd(JNIEnv* env, jstring s) {
    if (s == nullptr) return {};
    const char* c = env->GetStringUTFChars(s, nullptr);
    if (c == nullptr) return {};
    std::string out(c);
    env->ReleaseStringUTFChars(s, c);
    return out;
}

// Menyalin array JVM ke vektor (tanpa menahan pointer ke memori JVM).
bool copyInts(JNIEnv* env, jintArray a, std::vector<int32_t>& out) {
    if (a == nullptr) return false;
    const jsize n = env->GetArrayLength(a);
    out.resize(static_cast<size_t>(n));
    if (n > 0) env->GetIntArrayRegion(a, 0, n, reinterpret_cast<jint*>(out.data()));
    return !env->ExceptionCheck();
}

bool copyFloats(JNIEnv* env, jfloatArray a, std::vector<float>& out) {
    if (a == nullptr) return false;
    const jsize n = env->GetArrayLength(a);
    out.resize(static_cast<size_t>(n));
    if (n > 0) env->GetFloatArrayRegion(a, 0, n, out.data());
    return !env->ExceptionCheck();
}

}  // namespace

extern "C" {

JNIEXPORT jlong JNICALL Java_id_voca_engine_NativeEngine_resamplerCreate(JNIEnv*, jclass, jint inRate, jint outRate,
                                                                        jint channels) {
    try {
        if (inRate <= 0 || outRate <= 0 || channels <= 0) return 0;
        return reinterpret_cast<jlong>(new ResamplerHandle(inRate, outRate, channels));
    } catch (...) {
        return 0;
    }
}

JNIEXPORT jfloatArray JNICALL Java_id_voca_engine_NativeEngine_resamplerProcess(JNIEnv* env, jclass, jlong h,
                                                                               jfloatArray input, jint frames) {
    try {
        if (h == 0 || input == nullptr || frames < 0) return nullptr;
        auto* r = reinterpret_cast<ResamplerHandle*>(h);
        const jlong n = static_cast<jlong>(frames) * r->channels;
        if (n > env->GetArrayLength(input)) return nullptr;
        r->in.resize(static_cast<size_t>(n));
        if (n > 0) env->GetFloatArrayRegion(input, 0, static_cast<jsize>(n), r->in.data());
        r->out.clear();
        r->resampler.process(r->in.data(), frames, r->out);
        return toFloatArray(env, r->out);
    } catch (...) {
        return nullptr;
    }
}

JNIEXPORT jfloatArray JNICALL Java_id_voca_engine_NativeEngine_resamplerFinish(JNIEnv* env, jclass, jlong h) {
    try {
        if (h == 0) return nullptr;
        auto* r = reinterpret_cast<ResamplerHandle*>(h);
        r->out.clear();
        r->resampler.finish(r->out);
        return toFloatArray(env, r->out);
    } catch (...) {
        return nullptr;
    }
}

JNIEXPORT void JNICALL Java_id_voca_engine_NativeEngine_resamplerDestroy(JNIEnv*, jclass, jlong h) {
    delete reinterpret_cast<ResamplerHandle*>(h);
}


JNIEXPORT jlong JNICALL Java_id_voca_engine_NativeEngine_create(JNIEnv*, jclass) {
    try {
        return reinterpret_cast<jlong>(new EngineHandle());
    } catch (...) {
        return 0;
    }
}

JNIEXPORT void JNICALL Java_id_voca_engine_NativeEngine_destroy(JNIEnv*, jclass, jlong h) {
    try {
        if (h == 0) return;
        EngineHandle* e = eng(h);
        e->output.stop();  // stream berhenti sebelum EngineCore dihancurkan
        delete e;
    } catch (...) {
    }
}

JNIEXPORT jboolean JNICALL Java_id_voca_engine_NativeEngine_loadSource(JNIEnv* env, jclass, jlong h, jstring path) {
    try {
        if (h == 0) return JNI_FALSE;
        EngineHandle* e = eng(h);
        std::string err;
        auto src = ChunkedFileSource::open(toStd(env, path), &err);
        if (!src) {
            e->lastError = err;
            return JNI_FALSE;
        }
        if (!src->waitReady(500)) {
            e->lastError = "sumber audio belum siap dalam 500 ms";
            return JNI_FALSE;
        }
        if (!e->core.setSource(std::move(src))) {
            e->lastError = "antrean pesan mesin penuh";
            return JNI_FALSE;
        }
        return JNI_TRUE;
    } catch (...) {
        return JNI_FALSE;
    }
}

// Kode GraphError (0 = Ok). 98 = handle salah, 99 = galat tak dikenal.
JNIEXPORT jint JNICALL Java_id_voca_engine_NativeEngine_setGraph(JNIEnv* env, jclass, jlong h, jintArray ints,
                                                                  jfloatArray floats) {
    try {
        if (h == 0) return kBadHandle;
        std::vector<int32_t> i;
        std::vector<float> f;
        if (!copyInts(env, ints, i) || !copyFloats(env, floats, f)) return static_cast<jint>(GraphError::BadEncoding);
        GraphDesc desc;
        GraphError err = decodeGraph(i.data(), static_cast<int>(i.size()), f.data(), static_cast<int>(f.size()), desc);
        if (err != GraphError::Ok) return static_cast<jint>(err);
        err = GraphError::Ok;
        if (!eng(h)->core.setGraph(desc, &err)) return err == GraphError::Ok ? kUnknownFailure : static_cast<jint>(err);
        return 0;
    } catch (...) {
        return kUnknownFailure;
    }
}

JNIEXPORT jboolean JNICALL Java_id_voca_engine_NativeEngine_setParam(JNIEnv*, jclass, jlong h, jint node, jint index,
                                                                      jfloat value) {
    try {
        return h != 0 && eng(h)->core.setParam(node, index, value) ? JNI_TRUE : JNI_FALSE;
    } catch (...) {
        return JNI_FALSE;
    }
}

JNIEXPORT jboolean JNICALL Java_id_voca_engine_NativeEngine_setNodeBypass(JNIEnv*, jclass, jlong h, jint node,
                                                                           jboolean bypass) {
    try {
        return h != 0 && eng(h)->core.setNodeBypass(node, bypass == JNI_TRUE) ? JNI_TRUE : JNI_FALSE;
    } catch (...) {
        return JNI_FALSE;
    }
}

JNIEXPORT jboolean JNICALL Java_id_voca_engine_NativeEngine_setGlobalBypass(JNIEnv*, jclass, jlong h, jboolean bypass) {
    try {
        return h != 0 && eng(h)->core.setGlobalBypass(bypass == JNI_TRUE) ? JNI_TRUE : JNI_FALSE;
    } catch (...) {
        return JNI_FALSE;
    }
}

// Memulai stream bila belum berjalan, lalu play. Stream tetap terbuka saat pause (menghasilkan senyap) sampai
// suspendOutput dipanggil.
JNIEXPORT jboolean JNICALL Java_id_voca_engine_NativeEngine_play(JNIEnv*, jclass, jlong h, jint burstMultiplier) {
    try {
        if (h == 0) return JNI_FALSE;
        EngineHandle* e = eng(h);
        // started() (bukan running()): selama stream dibuka ulang, running() false padahal start() sudah berhasil.
        // Stream baru dari pembukaan ulang langsung memutar karena core sudah di-play.
        if (!e->output.started()) {
            std::string err;
            if (!e->output.start(e->core, burstMultiplier, &err)) {
                e->lastError = err;
                return JNI_FALSE;
            }
        }
        e->core.play();
        return JNI_TRUE;
    } catch (...) {
        return JNI_FALSE;
    }
}

JNIEXPORT void JNICALL Java_id_voca_engine_NativeEngine_pause(JNIEnv*, jclass, jlong h) {
    try {
        if (h != 0) eng(h)->core.pause();
    } catch (...) {
    }
}

JNIEXPORT void JNICALL Java_id_voca_engine_NativeEngine_suspendOutput(JNIEnv*, jclass, jlong h) {
    try {
        if (h == 0) return;
        eng(h)->core.pause();
        eng(h)->output.stop();
    } catch (...) {
    }
}

JNIEXPORT jboolean JNICALL Java_id_voca_engine_NativeEngine_seek(JNIEnv*, jclass, jlong h, jlong frame) {
    try {
        return h != 0 && eng(h)->core.seek(frame) ? JNI_TRUE : JNI_FALSE;
    } catch (...) {
        return JNI_FALSE;
    }
}

JNIEXPORT jboolean JNICALL Java_id_voca_engine_NativeEngine_setLoop(JNIEnv*, jclass, jlong h, jlong start, jlong end) {
    try {
        return h != 0 && eng(h)->core.setLoop(start, end) ? JNI_TRUE : JNI_FALSE;
    } catch (...) {
        return JNI_FALSE;
    }
}

JNIEXPORT jboolean JNICALL Java_id_voca_engine_NativeEngine_clearLoop(JNIEnv*, jclass, jlong h) {
    try {
        return h != 0 && eng(h)->core.clearLoop() ? JNI_TRUE : JNI_FALSE;
    } catch (...) {
        return JNI_FALSE;
    }
}

// [peakL, peakR, rmsL, rmsR]; puncak direset sejak pembacaan terakhir.
JNIEXPORT jfloatArray JNICALL Java_id_voca_engine_NativeEngine_meters(JNIEnv* env, jclass, jlong h) {
    try {
        float v[4] = {0, 0, 0, 0};
        if (h != 0) {
            const Meters m = eng(h)->core.meters();
            v[0] = m.peakL;
            v[1] = m.peakR;
            v[2] = m.rmsL;
            v[3] = m.rmsR;
        }
        jfloatArray out = env->NewFloatArray(4);
        if (out != nullptr) env->SetFloatArrayRegion(out, 0, 4, v);
        return out;
    } catch (...) {
        return nullptr;
    }
}

// Indeks (lihat EngineStats di Kotlin): 0 callbacks, 1 avgMicros, 2 maxMicros, 3 underrunFrames, 4 positionFrames,
// 5 sampleRate, 6 framesPerBurst, 7 bufferFrames, 8 xruns, 9 latencyMs, 10 api, 11 performanceMode,
// 12 sharingMode, 13 reopenCount, 14 graphLatencyFrames, 15 graphTailFrames, 16 running, 17 finished.
JNIEXPORT jdoubleArray JNICALL Java_id_voca_engine_NativeEngine_stats(JNIEnv* env, jclass, jlong h) {
    try {
        double v[18] = {};
        if (h != 0) {
            EngineHandle* e = eng(h);
            const Stats s = e->core.stats();
            const StreamInfo i = e->output.info();
            v[0] = static_cast<double>(s.callbacks);
            v[1] = s.avgMicros;
            v[2] = s.maxMicros;
            v[3] = static_cast<double>(s.underrunFrames);
            v[4] = static_cast<double>(e->core.positionFrames());
            v[5] = i.sampleRate;
            v[6] = i.framesPerBurst;
            v[7] = i.bufferFrames;
            v[8] = i.xruns;
            v[9] = i.latencyMs;
            v[10] = i.api;
            v[11] = i.performanceMode;
            v[12] = i.sharingMode;
            v[13] = i.reopenCount;
            v[14] = e->core.graphLatencyFrames();
            v[15] = e->core.graphTailFrames();
            v[16] = i.running ? 1.0 : 0.0;
            v[17] = e->core.finished() ? 1.0 : 0.0;
        }
        jdoubleArray out = env->NewDoubleArray(18);
        if (out != nullptr) env->SetDoubleArrayRegion(out, 0, 18, v);
        return out;
    } catch (...) {
        return nullptr;
    }
}

JNIEXPORT jstring JNICALL Java_id_voca_engine_NativeEngine_lastError(JNIEnv* env, jclass, jlong h) {
    try {
        return env->NewStringUTF(h != 0 ? eng(h)->lastError.c_str() : "handle tidak valid");
    } catch (...) {
        return nullptr;
    }
}

// Harus dipanggil sebelum play (kontrak EngineCore::enableCapture). Ditolak bila stream sudah dibuka atau render
// sudah berjalan, karena thread audio sedang menulis ke buffer capture.
JNIEXPORT jboolean JNICALL Java_id_voca_engine_NativeEngine_enableCapture(JNIEnv*, jclass, jlong h, jint frames) {
    try {
        if (h == 0) return JNI_FALSE;
        EngineHandle* e = eng(h);
        if (e->output.started()) return JNI_FALSE;
        return e->core.enableCapture(frames) ? JNI_TRUE : JNI_FALSE;
    } catch (...) {
        return JNI_FALSE;
    }
}

JNIEXPORT jint JNICALL Java_id_voca_engine_NativeEngine_readCapture(JNIEnv* env, jclass, jlong h, jfloatArray out,
                                                                     jint maxFrames) {
    try {
        if (h == 0 || out == nullptr || maxFrames <= 0) return 0;
        const jsize cap = env->GetArrayLength(out) / 2;
        const int want = std::min<int>(maxFrames, cap);
        std::vector<float> buf(static_cast<size_t>(want) * 2);
        const int n = eng(h)->core.readCapture(buf.data(), want);
        if (n > 0) env->SetFloatArrayRegion(out, 0, n * 2, buf.data());
        return n;
    } catch (...) {
        return 0;
    }
}

JNIEXPORT jint JNICALL Java_id_voca_engine_NativeEngine_paramCount(JNIEnv*, jclass, jint type) {
    try {
        const NodeInfo* info = nodeInfo(type);
        return info != nullptr ? info->paramCount : -1;
    } catch (...) {
        return -1;
    }
}

// [default0, min0, max0, default1, min1, max1, ...] atau null bila tipe tidak dikenal. Sumber kebenaran tabel
// parameter adalah NodeInfo; tes perangkat membandingkannya dengan NodeType di Kotlin.
JNIEXPORT jfloatArray JNICALL Java_id_voca_engine_NativeEngine_paramInfo(JNIEnv* env, jclass, jint type) {
    try {
        const NodeInfo* info = nodeInfo(type);
        if (info == nullptr) return nullptr;
        std::vector<float> flat;
        flat.reserve(static_cast<size_t>(info->paramCount) * 3);
        for (int i = 0; i < info->paramCount; ++i) {
            flat.push_back(info->defaults[static_cast<size_t>(i)]);
            flat.push_back(info->mins[static_cast<size_t>(i)]);
            flat.push_back(info->maxs[static_cast<size_t>(i)]);
        }
        jfloatArray out = env->NewFloatArray(static_cast<jsize>(flat.size()));
        if (out == nullptr) return nullptr;
        if (!flat.empty()) env->SetFloatArrayRegion(out, 0, static_cast<jsize>(flat.size()), flat.data());
        return out;
    } catch (...) {
        return nullptr;
    }
}

// Pesan galat analisis terakhir pada thread JVM pemanggil (thread JVM selalu dipetakan ke satu thread native).
thread_local std::string g_analyzeError;

// [lufs, peakDb, noiseFloorDb, roomToneDb, frames, truePeakDb] atau null bila gagal (pesan lewat analyzeError). -inf dipertahankan.
JNIEXPORT jdoubleArray JNICALL Java_id_voca_engine_NativeEngine_analyze(JNIEnv* env, jclass, jstring path, jlong start,
                                                                       jlong end, jboolean monoMode, jboolean truePeak) {
    try {
        g_analyzeError.clear();
        if (path == nullptr) {
            g_analyzeError = "path kosong";
            return nullptr;
        }
        const std::string p = toStd(env, path);
        AnalysisResult r{};
        std::string err;
        if (!analyzeFile(p.c_str(), static_cast<int64_t>(start), static_cast<int64_t>(end), monoMode == JNI_TRUE, &r,
                         &err, truePeak == JNI_TRUE)) {
            g_analyzeError = err.empty() ? "analisis gagal" : err;
            return nullptr;
        }
        const double v[6] = {r.lufs, r.peakDb, r.noiseFloorDb, r.roomToneDb, static_cast<double>(r.frames), r.truePeakDb};
        jdoubleArray out = env->NewDoubleArray(6);
        if (out == nullptr) return nullptr;
        env->SetDoubleArrayRegion(out, 0, 6, v);
        return out;
    } catch (...) {
        g_analyzeError = "galat tak terduga saat analisis";
        return nullptr;
    }
}

JNIEXPORT jstring JNICALL Java_id_voca_engine_NativeEngine_analyzeError(JNIEnv* env, jclass) {
    try {
        return env->NewStringUTF(g_analyzeError.c_str());
    } catch (...) {
        return nullptr;
    }
}

JNIEXPORT jlong JNICALL Java_id_voca_engine_NativeEngine_masterOpen(JNIEnv* env, jclass, jstring input, jstring output,
                                                                    jboolean mono, jdouble gainDb, jboolean limit,
                                                                    jdouble ceilingDb) {
    try {
        MasterOptions options;
        options.mono = mono == JNI_TRUE;
        options.gainDb = gainDb;
        options.limit = limit == JNI_TRUE;
        options.ceilingDb = ceilingDb;
        auto job = std::make_unique<MasterJob>(toStd(env, input), toStd(env, output), options);
        std::string error;
        return job->open(&error) ? reinterpret_cast<jlong>(job.release()) : 0;
    } catch (...) {
        return 0;
    }
}

// 0 = masih ada, 1 = selesai, 2 = gagal.
JNIEXPORT jint JNICALL Java_id_voca_engine_NativeEngine_masterStep(JNIEnv*, jclass, jlong h) {
    try {
        if (h == 0) return 2;
        std::string error;
        return static_cast<jint>(reinterpret_cast<MasterJob*>(h)->step(&error));
    } catch (...) {
        return 2;
    }
}

JNIEXPORT jfloat JNICALL Java_id_voca_engine_NativeEngine_masterProgress(JNIEnv*, jclass, jlong h) {
    return h == 0 ? 0.0f : reinterpret_cast<MasterJob*>(h)->progress();
}

JNIEXPORT void JNICALL Java_id_voca_engine_NativeEngine_masterClose(JNIEnv*, jclass, jlong h) {
    delete reinterpret_cast<MasterJob*>(h);
}

JNIEXPORT void JNICALL Java_id_voca_engine_NativeEngine_debugHoldReopen(JNIEnv*, jclass, jlong h, jint ms) {
    try {
        if (h != 0) eng(h)->output.debugHoldReopen(ms);
    } catch (...) {
    }
}

JNIEXPORT void JNICALL Java_id_voca_engine_NativeEngine_debugForceReopen(JNIEnv*, jclass, jlong h) {
    try {
        if (h != 0) eng(h)->output.debugForceReopen();
    } catch (...) {
    }
}

JNIEXPORT void JNICALL Java_id_voca_engine_NativeEngine_debugInjectXruns(JNIEnv*, jclass, jlong h, jint n) {
    try {
        if (h != 0) eng(h)->output.debugInjectXruns(n);
    } catch (...) {
    }
}

// ---- Render offline ----

JNIEXPORT jlong JNICALL Java_id_voca_engine_NativeEngine_renderCreate(JNIEnv* env, jclass, jintArray ints,
                                                                       jfloatArray floats, jstring srcPath,
                                                                       jstring outPath, jlong start, jlong end) {
    try {
        std::vector<int32_t> i;
        std::vector<float> f;
        if (!copyInts(env, ints, i) || !copyFloats(env, floats, f)) return 0;
        auto j = std::make_unique<RenderJob>();
        if (decodeGraph(i.data(), static_cast<int>(i.size()), f.data(), static_cast<int>(f.size()), j->graph) !=
            GraphError::Ok)
            return 0;
        j->source = toStd(env, srcPath);
        j->output = toStd(env, outPath);
        j->options.startFrame = start;
        j->options.endFrame = end;
        return reinterpret_cast<jlong>(j.release());
    } catch (...) {
        return 0;
    }
}

// Blocking: panggil dari thread kerja. Kode: 0 Ok, 1 Cancelled, 2 IoError, 3 BadInput, 4 galat tak terduga.
JNIEXPORT jint JNICALL Java_id_voca_engine_NativeEngine_renderRun(JNIEnv*, jclass, jlong h) {
    try {
        if (h == 0) return kRenderBadInput;
        RenderJob* j = job(h);
        std::string err;
        auto src = ChunkedFileSource::open(j->source, &err);
        if (!src) {
            j->message = err;
            return kRenderBadInput;
        }
        WavFloatSink sink(j->output);
        const RenderResult r = renderOffline(j->graph, std::move(src), sink, j->options, &j->cancel, &j->progress);
        j->frames.store(r.framesWritten);
        j->message = r.message;
        switch (r.status) {
            case RenderResult::Status::Ok: return kRenderOk;
            case RenderResult::Status::Cancelled: return kRenderCancelled;
            case RenderResult::Status::IoError: return kRenderIoError;
            case RenderResult::Status::BadInput: return kRenderBadInput;
        }
        return kRenderCrash;
    } catch (...) {
        return kRenderCrash;
    }
}

JNIEXPORT jfloat JNICALL Java_id_voca_engine_NativeEngine_renderProgress(JNIEnv*, jclass, jlong h) {
    return h != 0 ? job(h)->progress.load() : 0.0f;
}

JNIEXPORT jlong JNICALL Java_id_voca_engine_NativeEngine_renderFrames(JNIEnv*, jclass, jlong h) {
    return h != 0 ? static_cast<jlong>(job(h)->frames.load()) : 0;
}

JNIEXPORT jstring JNICALL Java_id_voca_engine_NativeEngine_renderMessage(JNIEnv* env, jclass, jlong h) {
    try {
        return env->NewStringUTF(h != 0 ? job(h)->message.c_str() : "");
    } catch (...) {
        return nullptr;
    }
}

JNIEXPORT void JNICALL Java_id_voca_engine_NativeEngine_renderCancel(JNIEnv*, jclass, jlong h) {
    if (h != 0) job(h)->cancel.store(true);
}

JNIEXPORT void JNICALL Java_id_voca_engine_NativeEngine_renderDestroy(JNIEnv*, jclass, jlong h) {
    try {
        delete job(h);
    } catch (...) {
    }
}

}  // extern "C"
