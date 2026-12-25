// Deskripsi graf (data murni), validasi, dan decode dari array yang dikirim Kotlin lewat JNI.
#pragma once

#include <cstdint>
#include <vector>

#include "node_types.h"

namespace engine {

struct NodeDesc {
    int32_t id = 0;
    int32_t type = 0;
    bool bypass = false;
    std::vector<float> params;
};

struct EdgeDesc {
    int32_t from;
    int32_t to;
    int32_t slot;
};

struct GraphDesc {
    std::vector<NodeDesc> nodes;
    std::vector<EdgeDesc> edges;
};

enum class GraphError {
    Ok = 0,
    DuplicateId,
    UnknownNode,
    NeedOneSource,
    NeedOneOutput,
    Cycle,
    TooManyInputs,
    SlotInUse,
    BadSlot,
    BadParamCount,
    BadEncoding,
    QueueFull,  // antrean pesan mesin penuh; coba lagi
};

// Aturan: id unik; tipe dikenal; jumlah parameter sesuai; tepat satu Source dan satu Output; ujung kabel
// ada; Output tidak punya port keluaran (kabel dari Output -> BadSlot); jumlah masukan <= maxInputs;
// slot dalam rentang dan unik; tanpa siklus. Masukan yang tak tersambung diperbolehkan.
GraphError validateGraph(const GraphDesc& g);

// Tata letak ints: [1 (versi), nodeCount, edgeCount, per node: id, type, bypass(0/1), paramCount,
// per kabel: from, to, slot]. floats: seluruh parameter node berurutan. Tidak memvalidasi isi graf.
GraphError decodeGraph(const int32_t* ints, int nInts, const float* floats, int nFloats, GraphDesc& out);

}  // namespace engine
