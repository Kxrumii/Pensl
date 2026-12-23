#include "node_registry.h"

#include <map>

#include "nodes/builtin_nodes.h"

namespace engine {

namespace {

struct Entry {
    NodeInfo info;
    std::function<std::unique_ptr<Node>()> factory;  // kosong untuk Source dan Output
};

std::map<int, Entry> builtins() {
    std::map<int, Entry> t;
    NodeInfo src;
    src.maxInputs = 0;
    t[kSource] = {src, nullptr};
    NodeInfo outp;
    outp.maxInputs = 1;
    t[kOutput] = {outp, nullptr};
    t[kGain] = {gainInfo(), makeGain};
    t[kPan] = {panInfo(), makePan};
    t[kMix] = {mixInfo(), makeMix};
    t[kDelay] = {delayInfo(), makeDelay};
    t[kHpf] = {hpfInfo(), makeHpf};
    t[kEq3] = {eq3Info(), makeEq3};
    t[kExpander] = {expanderInfo(), makeExpander};
    t[kDeEsser] = {deEsserInfo(), makeDeEsser};
    t[kCompressor] = {compressorInfo(), makeCompressor};
    t[kLimiter] = {limiterInfo(), makeLimiter};
    t[kSaturation] = {saturationInfo(), makeSaturation};
    t[kTremolo] = {tremoloInfo(), makeTremolo};
    t[kFilter] = {filterInfo(), makeFilter};
    t[kChorus] = {chorusInfo(), makeChorus};
    t[kDoubler] = {doublerInfo(), makeDoubler};
    t[kReverb] = {reverbInfo(), makeReverb};
    t[kPitch] = {pitchInfo(), makePitch};
    t[kPitchHq] = {pitchHqInfo(), makePitchHq};
    t[kShimmer] = {shimmerInfo(), makeShimmer};
    t[kPhaser] = {phaserInfo(), makePhaser};
    t[kFlanger] = {flangerInfo(), makeFlanger};
    t[kVibrato] = {vibratoInfo(), makeVibrato};
    t[kWidth] = {widthInfo(), makeWidth};
    t[kBitcrusher] = {bitcrusherInfo(), makeBitcrusher};
    t[kPendar] = {pendarInfo(), makePendar};
    t[kEq5] = {eq5Info(), makeEq5};
    return t;
}

std::map<int, Entry>& table() {
    static std::map<int, Entry> t = builtins();
    return t;
}

}  // namespace

const NodeInfo* nodeInfo(int type) {
    auto it = table().find(type);
    return it == table().end() ? nullptr : &it->second.info;
}

std::unique_ptr<Node> createNode(int type) {
    auto it = table().find(type);
    if (it == table().end() || !it->second.factory) return nullptr;
    return it->second.factory();
}

void registerNodeType(int type, NodeInfo info, std::function<std::unique_ptr<Node>()> factory) {
    table()[type] = {std::move(info), std::move(factory)};
}

}  // namespace engine
