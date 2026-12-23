// Pemakaian: engine_render <masukan.fxpc> <keluaran.wav> <node>[:param=nilai,...] ...
//        atau: engine_render <masukan.fxpc> <keluaran.wav> --graph <berkas>
#include <cstdio>
#include <fstream>
#include <sstream>
#include <string>
#include <vector>

#include "render_chain.h"

int main(int argc, char** argv) {
    if (argc < 4) {
        std::fprintf(stderr, "pemakaian: %s <masukan.fxpc> <keluaran.wav> <node>[:param=nilai,...] ... | --graph <berkas>\n",
                     argv[0]);
        return 2;
    }
    const std::vector<std::string> nodes(argv + 3, argv + argc);
    std::string error;
    bool ok = false;
    if (nodes[0] == "--graph") {
        std::ifstream file(nodes.size() == 2 ? nodes[1] : std::string());
        std::ostringstream text;
        text << file.rdbuf();
        if (!file) {
            std::fprintf(stderr, "berkas graf tidak terbaca\n");
            return 1;
        }
        ok = tools::renderGraphText(argv[1], argv[2], text.str(), error);
    } else {
        ok = tools::renderChain(argv[1], argv[2], nodes, error);
    }
    if (!ok) {
        std::fprintf(stderr, "%s\n", error.c_str());
        return 1;
    }
    return 0;
}
