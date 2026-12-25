// Konstanta inti mesin. Nilai mengikuti rencana Tahap 1 dan dokumen arsitektur V2.
#pragma once

namespace engine {

constexpr int kSampleRate = 48000;      // Hz, tetap di seluruh mesin
constexpr int kMaxBlock = 1024;         // frame per potongan render
constexpr int kMaxMixInputs = 4;        // masukan maksimum node Mix
constexpr int kCrossfadeFrames = 960;   // 20 ms, ganti graf
constexpr int kParamRampFrames = 480;   // 10 ms, perubahan parameter

}  // namespace engine
