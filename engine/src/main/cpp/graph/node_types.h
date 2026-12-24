// Identitas tipe node. Nilai angka dipakai lintas JNI dan format graf tersimpan, jadi tidak boleh diubah.
#pragma once

#include <cstdint>

namespace engine {

enum NodeType : int32_t {
    kSource = 0,
    kOutput = 1,
    kGain = 10,
    kPan = 11,
    kMix = 12,
    kDelay = 13,
    kHpf = 14,
    kEq3 = 15,
    kExpander = 16,
    kDeEsser = 17,
    kCompressor = 18,
    kLimiter = 19,
    kSaturation = 20,
    kTremolo = 21,
    kFilter = 22,
    kChorus = 23,
    kDoubler = 24,
    kReverb = 25,
    kPitch = 26,
    kPitchHq = 27,
    kShimmer = 28,
    kPhaser = 29,
    kFlanger = 30,
    kVibrato = 31,
    kWidth = 33,
    kBitcrusher = 34,
    kEq5 = 32,
    // id 35 pernah dipakai node monolithic PENDAR (dipensiunkan di D-089).
};

}  // namespace engine
