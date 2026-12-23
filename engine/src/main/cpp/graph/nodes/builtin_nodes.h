// Node bawaan: Gain, Pan, Mix, Delay (Tahap 1) dan HPF, EQ3, Expander, De-esser, Kompresor, Limiter (Tahap 2). Info parameter dipakai registry dan node itu sendiri.
#pragma once

#include <memory>

#include "../node.h"
#include "../node_registry.h"

namespace engine {

const NodeInfo& gainInfo();
const NodeInfo& panInfo();
const NodeInfo& mixInfo();
const NodeInfo& delayInfo();
const NodeInfo& hpfInfo();
const NodeInfo& eq3Info();
const NodeInfo& expanderInfo();
const NodeInfo& deEsserInfo();
const NodeInfo& compressorInfo();
const NodeInfo& limiterInfo();
const NodeInfo& saturationInfo();
const NodeInfo& tremoloInfo();
const NodeInfo& filterInfo();
const NodeInfo& chorusInfo();
const NodeInfo& doublerInfo();
const NodeInfo& reverbInfo();
const NodeInfo& pitchInfo();
const NodeInfo& pitchHqInfo();
const NodeInfo& shimmerInfo();
const NodeInfo& phaserInfo();
const NodeInfo& flangerInfo();
const NodeInfo& vibratoInfo();
const NodeInfo& widthInfo();
const NodeInfo& bitcrusherInfo();
const NodeInfo& eq5Info();
const NodeInfo& pendarInfo();

std::unique_ptr<Node> makeGain();
std::unique_ptr<Node> makePan();
std::unique_ptr<Node> makeMix();
std::unique_ptr<Node> makeDelay();
std::unique_ptr<Node> makeHpf();
std::unique_ptr<Node> makeEq3();
std::unique_ptr<Node> makeExpander();
std::unique_ptr<Node> makeDeEsser();
std::unique_ptr<Node> makeCompressor();
std::unique_ptr<Node> makeLimiter();
std::unique_ptr<Node> makeSaturation();
std::unique_ptr<Node> makeTremolo();
std::unique_ptr<Node> makeFilter();
std::unique_ptr<Node> makeChorus();
std::unique_ptr<Node> makeDoubler();
std::unique_ptr<Node> makeReverb();
std::unique_ptr<Node> makePitch();
std::unique_ptr<Node> makePitchHq();
std::unique_ptr<Node> makeShimmer();
std::unique_ptr<Node> makePhaser();
std::unique_ptr<Node> makeFlanger();
std::unique_ptr<Node> makeVibrato();
std::unique_ptr<Node> makeWidth();
std::unique_ptr<Node> makeBitcrusher();
std::unique_ptr<Node> makeEq5();
std::unique_ptr<Node> makePendar();

}  // namespace engine
