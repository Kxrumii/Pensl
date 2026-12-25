#include "compiled_graph.h"

#include <algorithm>
#include <cmath>
#include <cstring>

#include "node_registry.h"

namespace engine {

void CompiledGraph::DelayLine::run(const float* inL, const float* inR, float* outL, float* outR, int frames) {
    for (int i = 0; i < frames; ++i) {
        const float il = inL[i];
        const float ir = inR[i];
        outL[i] = l[static_cast<size_t>(pos)];
        outR[i] = r[static_cast<size_t>(pos)];
        l[static_cast<size_t>(pos)] = il;
        r[static_cast<size_t>(pos)] = ir;
        if (++pos == n) pos = 0;
    }
}

CompiledGraph::~CompiledGraph() = default;

std::unique_ptr<CompiledGraph> CompiledGraph::compile(const GraphDesc& desc, GraphError* err) {
    const GraphError v = validateGraph(desc);
    if (err) *err = v;
    if (v != GraphError::Ok) return nullptr;

    std::map<int32_t, const NodeDesc*> byId;
    int32_t outputId = 0;
    for (const auto& n : desc.nodes) {
        byId[n.id] = &n;
        if (n.type == kOutput) outputId = n.id;
    }
    // Masukan tiap node: slot -> id produsen.
    std::map<int32_t, std::map<int32_t, int32_t>> inputsOf;
    for (const auto& e : desc.edges) inputsOf[e.to][e.slot] = e.from;

    // Jangkauan mundur dari Output.
    std::map<int32_t, bool> reachable;
    std::vector<int32_t> stack{outputId};
    while (!stack.empty()) {
        const int32_t id = stack.back();
        stack.pop_back();
        if (reachable[id]) continue;
        reachable[id] = true;
        for (const auto& [slot, from] : inputsOf[id]) stack.push_back(from);
    }

    // Urutan topologis (Kahn) hanya untuk node yang terjangkau dan bukan Source/Output.
    std::map<int32_t, int> indegree;
    for (const auto& n : desc.nodes) {
        if (!reachable[n.id] || n.type == kSource || n.type == kOutput) continue;
        int d = 0;
        for (const auto& [slot, from] : inputsOf[n.id]) {
            const NodeDesc* f = byId[from];
            if (f->type != kSource) ++d;
        }
        indegree[n.id] = d;
    }
    std::vector<int32_t> order;
    std::vector<int32_t> ready;
    for (const auto& [id, d] : indegree)
        if (d == 0) ready.push_back(id);
    while (!ready.empty()) {
        const int32_t id = ready.back();
        ready.pop_back();
        order.push_back(id);
        for (const auto& e : desc.edges) {
            if (e.from != id) continue;
            auto it = indegree.find(e.to);
            if (it != indegree.end() && --it->second == 0) ready.push_back(e.to);
        }
    }

    std::unique_ptr<CompiledGraph> g(new CompiledGraph());
    g->zero_.assign(kMaxBlock, 0.0f);
    g->clean_.alloc();
    std::map<int32_t, int> cumLatency;  // per id langkah, dihitung berurutan
    for (const auto& n : desc.nodes) {
        g->idToStep_[n.id] = (n.type == kSource || n.type == kOutput) ? kEndpoint : kPruned;
    }

    auto srcOf = [&](int32_t producerId) {
        const NodeDesc* f = byId[producerId];
        return f->type == kSource ? kSrcInput : g->idToStep_[producerId];
    };

    for (int32_t id : order) {
        const NodeDesc& nd = *byId[id];
        auto step = std::make_unique<Step>();
        step->id = id;
        step->node = createNode(nd.type);
        step->maxIn = nodeInfo(nd.type)->maxInputs;
        step->node->prepare();
        for (size_t i = 0; i < nd.params.size(); ++i) step->node->setParam(static_cast<int>(i), nd.params[i]);
        step->out.alloc();
        step->bypassBuf.alloc();
        step->bypass.reset(nd.bypass ? 1.0f : 0.0f);

        // Latensi masukan dan kompensasi: semua masukan yang tersambung disejajarkan ke yang terlambat.
        int maxLat = 0;
        for (const auto& [slot, from] : inputsOf[id]) {
            const int s = srcOf(from);
            const int lat = (s == kSrcInput) ? 0 : cumLatency[from];
            maxLat = std::max(maxLat, lat);
        }
        for (const auto& [slot, from] : inputsOf[id]) {
            const int s = srcOf(from);
            const int lat = (s == kSrcInput) ? 0 : cumLatency[from];
            step->src[slot] = s;
            const int comp = maxLat - lat;
            if (comp > 0) {
                step->compDelay[slot] = comp;
                step->comp[slot].alloc(comp);
                step->compBuf[slot].alloc();
            }
        }
        const int nodeLat = step->node->latencyFrames();
        if (nodeLat > 0) step->bypassDelay.alloc(nodeLat);
        cumLatency[id] = maxLat + nodeLat;

        g->idToStep_[id] = static_cast<int>(g->steps_.size());
        g->steps_.push_back(std::move(step));
    }

    // Output: masukan slot 0 (bila tersambung).
    auto outIn = inputsOf.find(outputId);
    if (outIn != inputsOf.end() && outIn->second.count(0)) {
        const int32_t from = outIn->second[0];
        g->outputSrc_ = srcOf(from);
        g->latency_ = (g->outputSrc_ == kSrcInput) ? 0 : cumLatency[from];
    }

    g->recomputeTail();
    g->reset();
    return g;
}

void CompiledGraph::reset() {
    for (auto& s : steps_) {
        s->node->reset();
        for (auto& c : s->comp) c.clear();
        s->bypassDelay.clear();
        s->bypass.reset(s->bypass.target());
    }
}

void CompiledGraph::recomputeTail() {
    // Langkah sudah berurutan topologis, jadi produsen selalu dihitung lebih dulu.
    for (auto& s : steps_) {
        int maxIn = 0;
        for (int k = 0; k < s->maxIn; ++k) {
            const int p = s->src[k];
            if (p >= 0) maxIn = std::max(maxIn, steps_[static_cast<size_t>(p)]->cumTail);
        }
        s->cumTail = s->node->tailFrames() + maxIn;
    }
    tail_.store(outputSrc_ >= 0 ? steps_[static_cast<size_t>(outputSrc_)]->cumTail : 0, std::memory_order_relaxed);
}

void CompiledGraph::resolve(int src, const float* srcL, const float* srcR, const float*& l, const float*& r) const {
    if (src == kSrcInput) {
        l = srcL;
        r = srcR;
    } else if (src == kSrcSilence) {
        l = zero_.data();
        r = zero_.data();
    } else {
        l = steps_[static_cast<size_t>(src)]->out.l.data();
        r = steps_[static_cast<size_t>(src)]->out.r.data();
    }
}

void CompiledGraph::process(const float* srcL, const float* srcR, float* outL, float* outR, int frames) {
    int done = 0;
    while (done < frames) {
        const int n = std::min(frames - done, kMaxBlock);
        const float* l = srcL + done;
        const float* r = srcR + done;
        // NaN atau tak hingga dari berkas akan menetap di umpan balik dan filter, jadi dinolkan di pintu masuk.
        // Data yang wajar tidak disalin, tetap identik bit demi bit.
        bool finite = true;
        for (int i = 0; i < n; ++i) finite = finite && std::isfinite(l[i]) && std::isfinite(r[i]);
        if (!finite) {
            for (int i = 0; i < n; ++i) {
                clean_.l[i] = std::isfinite(l[i]) ? l[i] : 0.0f;
                clean_.r[i] = std::isfinite(r[i]) ? r[i] : 0.0f;
            }
            l = clean_.l.data();
            r = clean_.r.data();
        }
        processChunk(l, r, outL + done, outR + done, n);
        done += n;
    }
}

void CompiledGraph::processChunk(const float* srcL, const float* srcR, float* outL, float* outR, int frames) {
    for (auto& sp : steps_) {
        Step& s = *sp;
        StereoIn ins[kMaxMixInputs];
        for (int k = 0; k < s.maxIn; ++k) {
            const float* l;
            const float* r;
            resolve(s.src[k], srcL, srcR, l, r);
            if (s.compDelay[k] > 0) {
                s.comp[k].run(l, r, s.compBuf[k].l.data(), s.compBuf[k].r.data(), frames);
                l = s.compBuf[k].l.data();
                r = s.compBuf[k].r.data();
            }
            ins[k] = {l, r};
        }
        s.node->process(ins, s.maxIn, StereoOut{s.out.l.data(), s.out.r.data()}, frames);

        // Jalur bypass: masukan 0, ditunda sebesar latensi node supaya sejajar dengan keluaran node.
        const float* pl = ins[0].l;
        const float* pr = ins[0].r;
        if (s.bypassDelay.n > 0) {
            s.bypassDelay.run(ins[0].l, ins[0].r, s.bypassBuf.l.data(), s.bypassBuf.r.data(), frames);
            pl = s.bypassBuf.l.data();
            pr = s.bypassBuf.r.data();
        }
        if (s.bypass.isRamping()) {
            float* ol = s.out.l.data();
            float* orr = s.out.r.data();
            for (int i = 0; i < frames; ++i) {
                const float b = s.bypass.next();
                ol[i] = (1.0f - b) * ol[i] + b * pl[i];
                orr[i] = (1.0f - b) * orr[i] + b * pr[i];
            }
        } else if (s.bypass.target() == 1.0f) {
            std::memcpy(s.out.l.data(), pl, static_cast<size_t>(frames) * sizeof(float));
            std::memcpy(s.out.r.data(), pr, static_cast<size_t>(frames) * sizeof(float));
        }
    }

    const float* l;
    const float* r;
    resolve(outputSrc_, srcL, srcR, l, r);
    std::memcpy(outL, l, static_cast<size_t>(frames) * sizeof(float));
    std::memcpy(outR, r, static_cast<size_t>(frames) * sizeof(float));
}

bool CompiledGraph::setParam(int nodeId, int index, float value) {
    auto it = idToStep_.find(nodeId);
    if (it == idToStep_.end() || it->second == kEndpoint) return false;
    if (it->second == kPruned) return true;
    Step& s = *steps_[static_cast<size_t>(it->second)];
    if (index < 0 || index >= s.node->paramCount()) return false;
    s.node->setParam(index, value);
    recomputeTail();
    return true;
}

bool CompiledGraph::setNodeBypass(int nodeId, bool bypass) {
    auto it = idToStep_.find(nodeId);
    if (it == idToStep_.end() || it->second == kEndpoint) return false;
    if (it->second == kPruned) return true;
    steps_[static_cast<size_t>(it->second)]->bypass.setTarget(bypass ? 1.0f : 0.0f, kParamRampFrames);
    return true;
}

}  // namespace engine
