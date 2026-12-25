// Tes deskripsi graf: validasi, decode dari array JNI, dan registry tipe node.
#include <vector>

#include "../graph/graph_desc.h"
#include "../graph/node_registry.h"
#include "test_harness.h"

using namespace engine;

namespace {

NodeDesc mk(int id, int type) {
    NodeDesc n;
    n.id = id;
    n.type = type;
    n.bypass = false;
    if (const NodeInfo* info = nodeInfo(type)) n.params = info->defaults;
    return n;
}

GraphDesc chain() {
    // Source(0) -> Gain(1) -> Output(2)
    GraphDesc g;
    g.nodes = {mk(0, kSource), mk(1, kGain), mk(2, kOutput)};
    g.edges = {{0, 1, 0}, {1, 2, 0}};
    return g;
}

}  // namespace

TEST(kotlin_only_noise_reduction_type_is_unknown_to_engine) {
    // NOISE_REDUCTION (id 40) hanya ada di model Kotlin; mesin harus menolaknya bila lolos dari EnginePlanner.
    CHECK(nodeInfo(40) == nullptr);
    CHECK(createNode(40) == nullptr);
    GraphDesc g = chain();
    g.nodes[1].type = 40;
    CHECK(validateGraph(g) != GraphError::Ok);
}

TEST(validate_accepts_simple_chain) { CHECK(validateGraph(chain()) == GraphError::Ok); }

TEST(validate_accepts_unconnected_output) {
    GraphDesc g;
    g.nodes = {mk(0, kSource), mk(1, kOutput)};
    CHECK(validateGraph(g) == GraphError::Ok);
}

TEST(validate_accepts_fanout_and_parallel_mix) {
    GraphDesc g;
    g.nodes = {mk(0, kSource), mk(1, kGain), mk(2, kGain), mk(3, kMix), mk(4, kOutput)};
    g.edges = {{0, 1, 0}, {0, 2, 0}, {1, 3, 0}, {2, 3, 1}, {3, 4, 0}};
    CHECK(validateGraph(g) == GraphError::Ok);
}

TEST(validate_rejects_duplicate_ids) {
    GraphDesc g = chain();
    g.nodes[2].id = 1;
    CHECK(validateGraph(g) == GraphError::DuplicateId);
}

TEST(validate_rejects_unknown_node_type_and_edge_endpoint) {
    GraphDesc g = chain();
    g.nodes[1].type = 9999;
    CHECK(validateGraph(g) == GraphError::UnknownNode);
    GraphDesc h = chain();
    h.edges.push_back({1, 77, 0});
    CHECK(validateGraph(h) == GraphError::UnknownNode);
}

TEST(validate_rejects_cycle) {
    GraphDesc g;
    g.nodes = {mk(0, kSource), mk(1, kGain), mk(2, kGain), mk(3, kOutput)};
    g.edges = {{1, 2, 0}, {2, 1, 0}};  // A -> B -> A
    CHECK(validateGraph(g) == GraphError::Cycle);
    GraphDesc self;
    self.nodes = {mk(0, kSource), mk(1, kGain), mk(2, kOutput)};
    self.edges = {{1, 1, 0}};
    CHECK(validateGraph(self) == GraphError::Cycle);
}

TEST(validate_rejects_two_sources_or_none) {
    GraphDesc g = chain();
    g.nodes.push_back(mk(3, kSource));
    CHECK(validateGraph(g) == GraphError::NeedOneSource);
    GraphDesc h = chain();
    h.nodes.erase(h.nodes.begin());
    h.edges = {};
    CHECK(validateGraph(h) == GraphError::NeedOneSource);
}

TEST(validate_rejects_missing_or_two_outputs) {
    GraphDesc g = chain();
    g.nodes.push_back(mk(3, kOutput));
    CHECK(validateGraph(g) == GraphError::NeedOneOutput);
    GraphDesc h;
    h.nodes = {mk(0, kSource), mk(1, kGain)};
    CHECK(validateGraph(h) == GraphError::NeedOneOutput);
}

TEST(validate_rejects_mix_with_5_inputs) {
    GraphDesc g;
    g.nodes = {mk(0, kSource), mk(1, kMix), mk(2, kOutput)};
    g.edges = {{0, 1, 0}, {0, 1, 1}, {0, 1, 2}, {0, 1, 3}, {0, 1, 4}, {1, 2, 0}};
    CHECK(validateGraph(g) == GraphError::TooManyInputs);
}

TEST(validate_rejects_second_input_on_single_input_node) {
    GraphDesc g;
    g.nodes = {mk(0, kSource), mk(1, kGain), mk(2, kGain), mk(3, kOutput)};
    g.edges = {{0, 2, 0}, {1, 2, 1}};
    CHECK(validateGraph(g) == GraphError::TooManyInputs);
}

TEST(validate_rejects_slot_used_twice_and_bad_slot) {
    GraphDesc g;
    g.nodes = {mk(0, kSource), mk(1, kMix), mk(2, kOutput)};
    g.edges = {{0, 1, 2}, {0, 1, 2}, {1, 2, 0}};
    CHECK(validateGraph(g) == GraphError::SlotInUse);
    GraphDesc h = chain();
    h.edges[0].slot = 3;  // Gain hanya punya slot 0
    CHECK(validateGraph(h) == GraphError::BadSlot);
    GraphDesc k = chain();
    k.edges[0].slot = -1;
    CHECK(validateGraph(k) == GraphError::BadSlot);
}

TEST(validate_rejects_edge_out_of_output_node) {
    GraphDesc g = chain();
    g.nodes.push_back(mk(3, kGain));
    g.edges.push_back({2, 3, 0});  // Output tidak punya port keluaran
    CHECK(validateGraph(g) == GraphError::BadSlot);
}

TEST(validate_rejects_wrong_param_count) {
    GraphDesc g = chain();
    g.nodes[1].params = {0.0f, 1.0f};
    CHECK(validateGraph(g) == GraphError::BadParamCount);
}

TEST(decode_roundtrip) {
    const int32_t ints[] = {1, 3, 2, 0, 0, 0, 0, 1, 10, 0, 1, 2, 1, 0, 0, 0, 1, 0, 1, 2, 0};
    const float floats[] = {-6.0f};
    GraphDesc g;
    CHECK(decodeGraph(ints, 21, floats, 1, g) == GraphError::Ok);
    CHECK_EQ(static_cast<int>(g.nodes.size()), 3);
    CHECK_EQ(static_cast<int>(g.edges.size()), 2);
    CHECK_EQ(g.nodes[1].id, 1);
    CHECK_EQ(g.nodes[1].type, static_cast<int>(kGain));
    CHECK(!g.nodes[1].bypass);
    CHECK_EQ(static_cast<int>(g.nodes[1].params.size()), 1);
    CHECK(g.nodes[1].params[0] == -6.0f);
    CHECK_EQ(g.edges[1].from, 1);
    CHECK_EQ(g.edges[1].to, 2);
    CHECK(validateGraph(g) == GraphError::Ok);
}

TEST(decode_rejects_truncated_arrays_and_bad_header) {
    const int32_t ints[] = {1, 3, 2, 0, 0, 0, 0, 1, 10, 0, 1, 2, 1, 0, 0, 0, 1, 0, 1, 2, 0};
    const float floats[] = {-6.0f};
    GraphDesc g;
    CHECK(decodeGraph(ints, 20, floats, 1, g) == GraphError::BadEncoding);  // int kurang satu
    CHECK(decodeGraph(ints, 21, floats, 0, g) == GraphError::BadEncoding);  // float kurang
    CHECK(decodeGraph(ints, 2, floats, 1, g) == GraphError::BadEncoding);   // header terpotong
    CHECK(decodeGraph(nullptr, 0, nullptr, 0, g) == GraphError::BadEncoding);
    const float two[] = {-6.0f, 0.0f};
    CHECK(decodeGraph(ints, 21, two, 2, g) == GraphError::BadEncoding);  // float berlebih
}

TEST(decode_rejects_unknown_layout_version_and_hostile_counts) {
    int32_t ints[] = {2, 0, 0};
    GraphDesc g;
    CHECK(decodeGraph(ints, 3, nullptr, 0, g) == GraphError::BadEncoding);
    int32_t huge[] = {1, 2000000000, 2000000000};
    CHECK(decodeGraph(huge, 3, nullptr, 0, g) == GraphError::BadEncoding);
    int32_t neg[] = {1, -1, 0};
    CHECK(decodeGraph(neg, 3, nullptr, 0, g) == GraphError::BadEncoding);
    int32_t badBypass[] = {1, 1, 0, 0, 0, 5, 0};
    CHECK(decodeGraph(badBypass, 7, nullptr, 0, g) == GraphError::BadEncoding);
}

TEST(registry_knows_builtin_and_custom_types) {
    CHECK(nodeInfo(kGain) != nullptr);
    CHECK(nodeInfo(9999) == nullptr);
    CHECK(createNode(9999) == nullptr);
    CHECK(createNode(kSource) == nullptr);  // Source dan Output ditangani graf, bukan Node
    CHECK_EQ(nodeInfo(kSource)->maxInputs, 0);
    CHECK_EQ(nodeInfo(kOutput)->maxInputs, 1);
    CHECK_EQ(nodeInfo(kMix)->maxInputs, 4);
    CHECK_EQ(nodeInfo(kDelay)->paramCount, 7);
    for (int t : {static_cast<int>(kGain), static_cast<int>(kPan), static_cast<int>(kMix), static_cast<int>(kDelay)}) {
        const NodeInfo* info = nodeInfo(t);
        CHECK_EQ(static_cast<int>(info->defaults.size()), info->paramCount);
        CHECK_EQ(static_cast<int>(info->mins.size()), info->paramCount);
        CHECK_EQ(static_cast<int>(info->maxs.size()), info->paramCount);
        auto node = createNode(t);
        CHECK(node != nullptr);
        CHECK_EQ(node->paramCount(), info->paramCount);
    }
}
