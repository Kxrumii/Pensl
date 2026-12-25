// Tabel tipe node: metadata parameter dan pabrik. Source dan Output punya metadata tapi tidak punya
// objek Node (ditangani langsung oleh graf terkompilasi).
#pragma once

#include <functional>
#include <memory>
#include <vector>

#include "node.h"
#include "node_types.h"

namespace engine {

struct NodeInfo {
    int paramCount = 0;
    std::vector<float> defaults, mins, maxs;
    int maxInputs = 1;
};

// nullptr bila tipe tidak dikenal.
const NodeInfo* nodeInfo(int type);
// nullptr bila tipe tidak dikenal atau tipe tanpa objek Node (Source, Output).
std::unique_ptr<Node> createNode(int type);
// Untuk node uji. Tidak thread-safe: panggil hanya sebelum thread lain memakai registry.
void registerNodeType(int type, NodeInfo info, std::function<std::unique_ptr<Node>()> factory);

}  // namespace engine
