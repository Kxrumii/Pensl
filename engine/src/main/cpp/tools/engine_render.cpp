// Pemakaian: engine_render <masukan.fxpc> <keluaran.wav> <node>[:param=nilai,...] ...
#include <cstdio>
#include <string>
#include <vector>

#include "render_chain.h"

int main(int argc, char** argv) {
    if (argc < 4) {
        std::fprintf(stderr, "pemakaian: %s <masukan.fxpc> <keluaran.wav> <node>[:param=nilai,...] ...\n", argv[0]);
        return 2;
    }
    const std::vector<std::string> nodes(argv + 3, argv + argc);
    std::string error;
    if (!tools::renderChain(argv[1], argv[2], nodes, error)) {
        std::fprintf(stderr, "%s\n", error.c_str());
        return 1;
    }
    return 0;
}
