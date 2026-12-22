#include "render_chain.h"

#include <cstdlib>
#include <map>

#include "../graph/node_registry.h"
#include "../graph/node_types.h"
#include "../io/chunked_file_source.h"
#include "../offline/offline_renderer.h"
#include "../offline/wav_float_sink.h"

namespace tools {
namespace {

struct Named {
    int type;
    std::vector<std::string> params;
};

// Nama parameter mengikuti NodeType.kt; urutannya sama dengan tabel di graph/nodes.
const std::map<std::string, Named>& catalog() {
    static const std::map<std::string, Named> t = {
        {"gain", {engine::kGain, {"gainDb"}}},
        {"pan", {engine::kPan, {"pan"}}},
        {"delay", {engine::kDelay, {"timeMs", "feedback", "mix", "pingPong", "lowCutHz", "highCutHz", "duck"}}},
        {"hpf", {engine::kHpf, {"cutoffHz"}}},
        {"eq3", {engine::kEq3, {"lowFreq", "lowGainDb", "midFreq", "midGainDb", "midQ", "highFreq", "highGainDb"}}},
        {"compressor", {engine::kCompressor, {"thresholdDb", "ratio", "kneeDb", "attackMs", "releaseMs", "makeupDb"}}},
        {"limiter", {engine::kLimiter, {"ceilingDb", "releaseMs"}}},
        {"saturation", {engine::kSaturation, {"driveDb", "toneHz", "outputDb", "mix"}}},
        {"tremolo", {engine::kTremolo, {"rateHz", "depth", "shape", "stereoPhase"}}},
        {"filter", {engine::kFilter, {"mode", "cutoffHz", "q", "lfoRateHz", "lfoDepthOct"}}},
        {"chorus", {engine::kChorus, {"rateHz", "depthMs", "mix", "width"}}},
        {"doubler", {engine::kDoubler, {"delayMs", "detuneCents", "mix", "width"}}},
        {"reverb",
         {engine::kReverb,
          {"size", "decayS", "damping", "preDelayMs", "width", "mix", "lowCutHz", "highCutHz", "duck"}}},
        {"pitch", {engine::kPitch, {"semitones", "cents", "mix"}}},
        {"pitch_hq", {engine::kPitchHq, {"semitones", "cents", "mix"}}},
        {"shimmer",
         {engine::kShimmer, {"size", "decayS", "damping", "amount", "direction", "mix", "algorithm", "duck"}}},
    };
    return t;
}

bool parseNode(const std::string& spec, int id, engine::NodeDesc& out, std::string& error) {
    const size_t colon = spec.find(':');
    const std::string name = spec.substr(0, colon);
    const auto it = catalog().find(name);
    if (it == catalog().end()) {
        error = "node tidak dikenal: " + name;
        return false;
    }
    out.id = id;
    out.type = it->second.type;
    out.bypass = false;
    out.params = engine::nodeInfo(out.type)->defaults;
    std::string rest = colon == std::string::npos ? "" : spec.substr(colon + 1);
    while (!rest.empty()) {
        const size_t comma = rest.find(',');
        const std::string pair = rest.substr(0, comma);
        rest = comma == std::string::npos ? "" : rest.substr(comma + 1);
        const size_t eq = pair.find('=');
        const std::string key = pair.substr(0, eq);
        const auto& names = it->second.params;
        size_t index = 0;
        while (index < names.size() && names[index] != key) ++index;
        if (index == names.size()) {
            error = "parameter tidak dikenal untuk " + name + ": " + key;
            return false;
        }
        const std::string value = eq == std::string::npos ? "" : pair.substr(eq + 1);
        char* end = nullptr;
        const float v = std::strtof(value.c_str(), &end);
        if (value.empty() || *end != '\0') {
            error = "nilai bukan angka untuk " + key + ": " + value;
            return false;
        }
        out.params[index] = v;
    }
    return true;
}

}  // namespace

bool renderChain(const std::string& inputPcm, const std::string& outputWav, const std::vector<std::string>& nodes,
                 std::string& error) {
    engine::GraphDesc graph;
    graph.nodes.push_back({0, engine::kSource, false, {}});
    int id = 0;
    for (const std::string& spec : nodes) {
        engine::NodeDesc node;
        if (!parseNode(spec, ++id, node, error)) return false;
        graph.nodes.push_back(node);
        graph.edges.push_back({id - 1, id, 0});
    }
    graph.nodes.push_back({id + 1, engine::kOutput, false, {}});
    graph.edges.push_back({id, id + 1, 0});

    auto source = engine::ChunkedFileSource::open(inputPcm, &error);
    if (!source) return false;
    if (!source->waitReady(10000)) {
        error = "sumber tidak siap: " + inputPcm;
        return false;
    }
    engine::WavFloatSink sink(outputWav);
    const engine::RenderResult result = engine::renderOffline(graph, std::move(source), sink, {}, nullptr, nullptr);
    if (result.status != engine::RenderResult::Status::Ok) {
        error = result.message.empty() ? "render gagal" : result.message;
        return false;
    }
    return true;
}

}  // namespace tools
