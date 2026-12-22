#include "graph_desc.h"

#include <map>

#include "node_registry.h"

namespace engine {

GraphError validateGraph(const GraphDesc& g) {
    std::map<int32_t, const NodeDesc*> byId;
    for (const auto& n : g.nodes) {
        if (!byId.emplace(n.id, &n).second) return GraphError::DuplicateId;
    }
    int sources = 0;
    int outputs = 0;
    for (const auto& n : g.nodes) {
        if (nodeInfo(n.type) == nullptr) return GraphError::UnknownNode;
    }
    for (const auto& n : g.nodes) {
        if (static_cast<int>(n.params.size()) != nodeInfo(n.type)->paramCount) return GraphError::BadParamCount;
        if (n.type == kSource) ++sources;
        if (n.type == kOutput) ++outputs;
    }
    if (sources != 1) return GraphError::NeedOneSource;
    if (outputs != 1) return GraphError::NeedOneOutput;

    for (const auto& e : g.edges) {
        auto from = byId.find(e.from);
        auto to = byId.find(e.to);
        if (from == byId.end() || to == byId.end()) return GraphError::UnknownNode;
        if (from->second->type == kOutput) return GraphError::BadSlot;
    }

    std::map<int32_t, std::vector<int32_t>> slotsByNode;
    for (const auto& e : g.edges) slotsByNode[e.to].push_back(e.slot);
    for (const auto& [id, slots] : slotsByNode) {
        const int maxIn = nodeInfo(byId[id]->type)->maxInputs;
        if (static_cast<int>(slots.size()) > maxIn) return GraphError::TooManyInputs;
        std::vector<bool> used(static_cast<size_t>(maxIn), false);
        for (int32_t s : slots) {
            if (s < 0 || s >= maxIn) return GraphError::BadSlot;
            if (used[static_cast<size_t>(s)]) return GraphError::SlotInUse;
            used[static_cast<size_t>(s)] = true;
        }
    }

    // Siklus: algoritma Kahn. Bila tidak semua node bisa diurutkan, ada siklus.
    std::map<int32_t, int> indegree;
    for (const auto& n : g.nodes) indegree[n.id] = 0;
    for (const auto& e : g.edges) ++indegree[e.to];
    std::vector<int32_t> ready;
    for (const auto& [id, d] : indegree)
        if (d == 0) ready.push_back(id);
    size_t visited = 0;
    while (!ready.empty()) {
        const int32_t id = ready.back();
        ready.pop_back();
        ++visited;
        for (const auto& e : g.edges) {
            if (e.from == id && --indegree[e.to] == 0) ready.push_back(e.to);
        }
    }
    if (visited != g.nodes.size()) return GraphError::Cycle;
    return GraphError::Ok;
}

GraphError decodeGraph(const int32_t* ints, int nInts, const float* floats, int nFloats, GraphDesc& out) {
    out.nodes.clear();
    out.edges.clear();
    if (ints == nullptr || nInts < 3 || nFloats < 0) return GraphError::BadEncoding;
    if (ints[0] != 1) return GraphError::BadEncoding;
    const int64_t nodeCount = ints[1];
    const int64_t edgeCount = ints[2];
    if (nodeCount < 0 || edgeCount < 0) return GraphError::BadEncoding;
    // Ukuran harus pas: cegah alokasi besar dari jumlah yang dipalsukan.
    if (3 + 4 * nodeCount + 3 * edgeCount != nInts) return GraphError::BadEncoding;

    GraphDesc g;
    g.nodes.reserve(static_cast<size_t>(nodeCount));
    g.edges.reserve(static_cast<size_t>(edgeCount));
    int pos = 3;
    int64_t floatPos = 0;
    for (int64_t i = 0; i < nodeCount; ++i) {
        NodeDesc n;
        n.id = ints[pos];
        n.type = ints[pos + 1];
        const int32_t bypass = ints[pos + 2];
        const int32_t paramCount = ints[pos + 3];
        pos += 4;
        if (bypass != 0 && bypass != 1) return GraphError::BadEncoding;
        if (paramCount < 0 || floatPos + paramCount > nFloats) return GraphError::BadEncoding;
        if (paramCount > 0 && floats == nullptr) return GraphError::BadEncoding;
        n.bypass = bypass == 1;
        n.params.assign(floats + floatPos, floats + floatPos + paramCount);
        floatPos += paramCount;
        g.nodes.push_back(std::move(n));
    }
    if (floatPos != nFloats) return GraphError::BadEncoding;
    for (int64_t i = 0; i < edgeCount; ++i) {
        g.edges.push_back({ints[pos], ints[pos + 1], ints[pos + 2]});
        pos += 3;
    }
    out = std::move(g);
    return GraphError::Ok;
}

}  // namespace engine
