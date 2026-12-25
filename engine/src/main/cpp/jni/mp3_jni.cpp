// JNI encoder MP3; lihat Mp3Encoder.kt.
#include <jni.h>

#include <vector>

#include "io/mp3_stream.h"

using engine::Mp3Stream;

namespace {

Mp3Stream* stream(jlong h) { return reinterpret_cast<Mp3Stream*>(h); }

jbyteArray toBytes(JNIEnv* env, const std::vector<unsigned char>& v) {
    jbyteArray out = env->NewByteArray(static_cast<jsize>(v.size()));
    if (out != nullptr && !v.empty())
        env->SetByteArrayRegion(out, 0, static_cast<jsize>(v.size()), reinterpret_cast<const jbyte*>(v.data()));
    return out;
}

}  // namespace

extern "C" {

JNIEXPORT jlong JNICALL Java_id_voca_engine_NativeEngine_mp3Create(JNIEnv*, jclass, jint sampleRate, jint channels,
                                                                   jint bitrateKbps, jint vbrQuality) {
    try {
        return reinterpret_cast<jlong>(Mp3Stream::create(sampleRate, channels, bitrateKbps, vbrQuality).release());
    } catch (...) {
        return 0;
    }
}

JNIEXPORT jbyteArray JNICALL Java_id_voca_engine_NativeEngine_mp3Encode(JNIEnv* env, jclass, jlong h,
                                                                        jfloatArray input, jint frames) {
    try {
        if (h == 0 || input == nullptr || frames < 0) return nullptr;
        const jlong n = static_cast<jlong>(frames) * stream(h)->channels();
        if (n > env->GetArrayLength(input)) return nullptr;
        std::vector<float> samples(static_cast<size_t>(n));
        if (n > 0) env->GetFloatArrayRegion(input, 0, static_cast<jsize>(n), samples.data());
        std::vector<unsigned char> out;
        return stream(h)->encode(samples.data(), frames, out) ? toBytes(env, out) : nullptr;
    } catch (...) {
        return nullptr;
    }
}

JNIEXPORT jbyteArray JNICALL Java_id_voca_engine_NativeEngine_mp3Finish(JNIEnv* env, jclass, jlong h) {
    try {
        if (h == 0) return nullptr;
        std::vector<unsigned char> out;
        return stream(h)->finish(out) ? toBytes(env, out) : nullptr;
    } catch (...) {
        return nullptr;
    }
}

JNIEXPORT jbyteArray JNICALL Java_id_voca_engine_NativeEngine_mp3Header(JNIEnv* env, jclass, jlong h) {
    try {
        return h == 0 ? nullptr : toBytes(env, stream(h)->headerFrame());
    } catch (...) {
        return nullptr;
    }
}

JNIEXPORT void JNICALL Java_id_voca_engine_NativeEngine_mp3Destroy(JNIEnv*, jclass, jlong h) { delete stream(h); }

}  // extern "C"
