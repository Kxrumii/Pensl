#include "render_chain.h"

#include <cstdlib>
#include <map>
#include <sstream>

#include "../graph/graph_desc.h"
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
        {"output", {engine::kOutput, {}}},
        {"gain", {engine::kGain, {"gainDb"}}},
        {"pan", {engine::kPan, {"pan"}}},
        {"mix", {engine::kMix, {"gain0", "gain1", "gain2", "gain3"}}},
        {"delay", {engine::kDelay, {"timeMs", "feedback", "mix", "pingPong", "lowCutHz", "highCutHz", "duck"}}},
        {"hpf", {engine::kHpf, {"cutoffHz"}}},
        {"eq3", {engine::kEq3, {"lowFreq", "lowGainDb", "midFreq", "midGainDb", "midQ", "highFreq", "highGainDb"}}},
        {"eq5",
         {engine::kEq5,
          {"lowFreq", "lowGainDb", "peak1Freq", "peak1GainDb", "peak1Q", "peak2Freq", "peak2GainDb", "peak2Q",
           "peak3Freq", "peak3GainDb", "peak3Q", "highFreq", "highGainDb"}}},
        {"compressor", {engine::kCompressor, {"thresholdDb", "ratio", "kneeDb", "attackMs", "releaseMs", "makeupDb"}}},
        {"limiter", {engine::kLimiter, {"ceilingDb", "releaseMs"}}},
        {"saturation", {engine::kSaturation, {"driveDb", "toneHz", "outputDb", "mix", "type"}}},
        {"bitcrusher", {engine::kBitcrusher, {"bits", "rateHz", "mix"}}},
        {"pendar", {engine::kPendar, {"drift", "width", "tail", "bright", "blend", "mix", "shimmer", "direction", "interval", "feed"}}},
        {"tremolo", {engine::kTremolo, {"rateHz", "depth", "shape", "stereoPhase"}}},
        {"vibrato", {engine::kVibrato, {"rateHz", "depthCents"}}},
        {"filter", {engine::kFilter, {"mode", "cutoffHz", "q", "lfoRateHz", "lfoDepthOct"}}},
        {"chorus",
         {engine::kChorus, {"rateHz", "depthMs", "mix", "width", "voices", "lowCutHz", "highCutHz"}}},
        {"flanger", {engine::kFlanger, {"rateHz", "depthMs", "delayMs", "feedback", "mix", "stereoPhase"}}},
        {"phaser", {engine::kPhaser, {"rateHz", "depth", "feedback", "stages", "mix", "stereoPhase"}}},
        {"doubler", {engine::kDoubler, {"delayMs", "detuneCents", "mix", "width"}}},
        {"width", {engine::kWidth, {"width", "bassMonoHz"}}},
        {"reverb",
         {engine::kReverb,
          {"size", "decayS", "damping", "preDelayMs", "width", "mix", "lowCutHz", "highCutHz", "duck", "feed"}}},
        {"pitch", {engine::kPitch, {"semitones", "cents", "mix"}}},
        {"pitch_hq", {engine::kPitchHq, {"semitones", "cents", "mix"}}},
        {"shimmer",
         {engine::kShimmer,
          {"size", "decayS", "damping", "amount", "direction", "mix", "algorithm", "duck", "lowCutHz", "highCutHz",
           "interval", "holdOnly", "feed"}}},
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

const char* describe(engine::GraphError e) {
    switch (e) {
        case engine::GraphError::DuplicateId: return "id node dipakai dua kali";
        case engine::GraphError::NeedOneSource: return "harus ada tepat satu sumber";
        case engine::GraphError::NeedOneOutput: return "harus ada tepat satu node output";
        case engine::GraphError::Cycle: return "graf mengandung siklus";
        case engine::GraphError::TooManyInputs: return "masukan node melebihi batas";
        case engine::GraphError::SlotInUse: return "satu slot masukan dipakai dua kabel";
        case engine::GraphError::BadSlot: return "kabel atau slot tidak sah";
        default: return "graf tidak sah";
    }
}

bool render(const engine::GraphDesc& graph, const std::string& inputPcm, const std::string& outputWav,
            std::string& error) {
    const engine::GraphError invalid = engine::validateGraph(graph);
    if (invalid != engine::GraphError::Ok) {
        error = describe(invalid);
        return false;
    }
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
    return render(graph, inputPcm, outputWav, error);
}

bool renderGraphText(const std::string& inputPcm, const std::string& outputWav, const std::string& graphText,
                     std::string& error) {
    engine::GraphDesc graph;
    graph.nodes.push_back({0, engine::kSource, false, {}});
    std::istringstream lines(graphText);
    std::string line;
    while (std::getline(lines, line)) {
        const size_t hash = line.find('#');
        std::istringstream words(line.substr(0, hash));
        std::string command;
        if (!(words >> command)) continue;
        if (command == "node") {
            int id = 0;
            std::string spec;
            if (!(words >> id >> spec)) {
                error = "baris node tidak lengkap: " + line;
                return false;
            }
            std::string extra;
            if (words >> extra) {
                error = "ada sisa di baris node: " + line;
                return false;
            }
            engine::NodeDesc node;
            if (!parseNode(spec, id, node, error)) return false;
            graph.nodes.push_back(node);
        } else if (command == "edge") {
            int from = 0, to = 0, slot = 0;
            if (!(words >> from >> to)) {
                error = "baris edge tidak lengkap: " + line;
                return false;
            }
            std::string token, extra;
            if (words >> token) {
                std::istringstream number(token);
                if (!(number >> slot) || !number.eof() || (words >> extra)) {
                    error = "slot bukan angka atau ada sisa di baris edge: " + line;
                    return false;
                }
            }
            graph.edges.push_back({from, to, slot});
        } else {
            error = "perintah tidak dikenal: " + command;
            return false;
        }
    }
    return render(graph, inputPcm, outputWav, error);
}

}  // namespace tools
