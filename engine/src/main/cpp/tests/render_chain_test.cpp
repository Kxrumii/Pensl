// Tes alat render host: rantai node dari argumen teks menjadi WAV.
#include <unistd.h>

#include <cstdint>
#include <cstdio>
#include <filesystem>
#include <fstream>
#include <string>
#include <vector>

#include "io/pcm_cache.h"
#include "test_harness.h"
#include "tools/render_chain.h"

namespace {

std::string tmp(const char* name) {
    return (std::filesystem::temp_directory_path() / (std::string("engine_tool_") + std::to_string(::getpid()) + "_" + name))
        .string();
}

// Jumlah frame pada WAV float stereo hasil alat (header 44 byte, 8 byte per frame).
int64_t wavFrames(const std::string& path) {
    return (static_cast<int64_t>(std::filesystem::file_size(path)) - 44) / 8;
}

std::string makeInput() {
    const std::string in = tmp("in.fxpc");
    const std::vector<float> x(4800, 0.25f);
    CHECK(engine::writePcmCache(in, x.data(), x.data(), 4800));
    return in;
}

}  // namespace

TEST(render_chain_writes_source_plus_tail) {
    const std::string in = makeInput();
    const std::string out = tmp("out.wav");
    std::string error;
    CHECK(tools::renderChain(in, out, {"gain:gainDb=-6"}, error));
    CHECK_EQ(wavFrames(out), 4800);
    CHECK(tools::renderChain(in, out, {"delay:timeMs=50,feedback=0,mix=0.5", "gain"}, error));
    CHECK_EQ(wavFrames(out), 4800 + 2400);
    std::filesystem::remove(in);
    std::filesystem::remove(out);
}

TEST(render_chain_rejects_unknown_names) {
    const std::string in = makeInput();
    const std::string out = tmp("bad.wav");
    std::string error;
    CHECK(!tools::renderChain(in, out, {"vocoder"}, error));
    CHECK(error.find("vocoder") != std::string::npos);
    CHECK(!tools::renderChain(in, out, {"gain:volume=1"}, error));
    CHECK(error.find("volume") != std::string::npos);
    CHECK(!tools::renderChain(in, out, {"gain:gainDb=keras"}, error));
    CHECK(error.find("keras") != std::string::npos);
    CHECK(!tools::renderChain(tmp("tidak-ada.fxpc"), out, {"gain"}, error));
    CHECK(!error.empty());
    CHECK(!std::filesystem::exists(out));
    std::filesystem::remove(in);
}

TEST(graph_file_parallel_equals_manual_mix) {
    const std::string in = makeInput();
    const std::string out = tmp("graf.wav");
    std::string error;
    const std::string graph =
        "# dua jalur sejajar\n"
        "node 1 mix\n"
        "node 2 gain:gainDb=-6\n"
        "node 3 output\n"
        "edge 0 1 0\n"
        "edge 0 2\n"
        "edge 2 1 1\n"
        "edge 1 3\n";
    CHECK(tools::renderGraphText(in, out, graph, error));
    CHECK_EQ(wavFrames(out), 4800);
    std::vector<float> data(4800 * 2);
    std::ifstream file(out, std::ios::binary);
    file.seekg(44);
    file.read(reinterpret_cast<char*>(data.data()), static_cast<std::streamsize>(data.size() * sizeof(float)));
    CHECK(static_cast<bool>(file));
    for (size_t i = 0; i < data.size(); i += 101) CHECK_NEAR(data[i], 0.25 * 1.501187, 0.001 * 0.25);
    std::filesystem::remove(in);
    std::filesystem::remove(out);
}

TEST(graph_file_cycle_is_rejected) {
    const std::string in = makeInput();
    const std::string out = tmp("siklus.wav");
    std::string error;
    CHECK(!tools::renderGraphText(in, out,
                                  "node 1 mix\nnode 2 gain\nnode 3 output\nedge 0 1 0\nedge 1 2\nedge 2 1 1\nedge 2 3\n",
                                  error));
    CHECK(error.find("siklus") != std::string::npos);
    CHECK(!std::filesystem::exists(out));
    std::filesystem::remove(in);
}

TEST(graph_file_unknown_node_is_rejected) {
    const std::string in = makeInput();
    const std::string out = tmp("asing.wav");
    std::string error;
    CHECK(!tools::renderGraphText(in, out, "node 1 vocoder\nnode 2 output\nedge 0 1\nedge 1 2\n", error));
    CHECK(error.find("vocoder") != std::string::npos);
    CHECK(!tools::renderGraphText(in, out, "node 1 gain\nedge 0 1\n", error));
    CHECK(!error.empty());
    CHECK(!tools::renderGraphText(in, out, "node 1 output\nsambung 0 1\n", error));
    CHECK(error.find("sambung") != std::string::npos);
    CHECK(!std::filesystem::exists(out));
    std::filesystem::remove(in);
}

TEST(graph_file_extra_words_are_rejected) {
    const std::string in = makeInput();
    const std::string out = tmp("sisa.wav");
    std::string error;
    CHECK(!tools::renderGraphText(in, out, "node 1 gain gainDb=3\nnode 2 output\nedge 0 1\nedge 1 2\n", error));
    CHECK(!error.empty());
    error.clear();
    CHECK(!tools::renderGraphText(in, out, "node 1 output\nedge 0 1 x\n", error));
    CHECK(!error.empty());
    error.clear();
    CHECK(!tools::renderGraphText(in, out, "node 1 output\nedge 0 1 0 0\n", error));
    CHECK(!error.empty());
}
