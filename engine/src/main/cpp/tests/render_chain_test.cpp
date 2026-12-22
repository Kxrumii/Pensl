// Tes alat render host: rantai node dari argumen teks menjadi WAV.
#include <unistd.h>

#include <cstdint>
#include <cstdio>
#include <filesystem>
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
    CHECK(!tools::renderChain(in, out, {"flanger"}, error));
    CHECK(error.find("flanger") != std::string::npos);
    CHECK(!tools::renderChain(in, out, {"gain:volume=1"}, error));
    CHECK(error.find("volume") != std::string::npos);
    CHECK(!tools::renderChain(in, out, {"gain:gainDb=keras"}, error));
    CHECK(error.find("keras") != std::string::npos);
    CHECK(!tools::renderChain(tmp("tidak-ada.fxpc"), out, {"gain"}, error));
    CHECK(!error.empty());
    CHECK(!std::filesystem::exists(out));
    std::filesystem::remove(in);
}
