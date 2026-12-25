// Format cache PCM (little-endian): header 32 byte lalu float32 interleaved.
//   [0]  magic "FXPC"        (4 byte)
//   [4]  versi uint32 = 1
//   [8]  channels uint32     (1 atau 2)
//   [12] sampleRate uint32   (harus 48000)
//   [16] frames uint64
//   [24] cadangan uint64 = 0
#pragma once

#include <cstdint>
#include <cstdio>
#include <cstring>
#include <string>
#include <vector>

#include "../core/constants.h"

namespace engine {

static_assert(__BYTE_ORDER__ == __ORDER_LITTLE_ENDIAN__, "format cache PCM mengasumsikan host little-endian");

constexpr int kPcmHeaderBytes = 32;
constexpr uint32_t kPcmVersion = 1;

// Menulis cache. r == nullptr berarti mono. frames == 0 menghasilkan berkas hanya-header.
// Penulisan lewat berkas sementara lalu rename, supaya pembaca tidak pernah melihat berkas setengah jadi.
inline bool writePcmCache(const std::string& path, const float* l, const float* r, int64_t frames) {
    if (frames < 0 || (frames > 0 && l == nullptr)) return false;
    const std::string tmp = path + ".tmp";
    std::FILE* f = std::fopen(tmp.c_str(), "wb");
    if (!f) return false;
    const uint32_t channels = r ? 2u : 1u;
    const uint32_t rate = static_cast<uint32_t>(kSampleRate);
    const uint64_t frameCount = static_cast<uint64_t>(frames);
    const uint64_t reserved = 0;
    bool ok = std::fwrite("FXPC", 1, 4, f) == 4 && std::fwrite(&kPcmVersion, 4, 1, f) == 1 &&
              std::fwrite(&channels, 4, 1, f) == 1 && std::fwrite(&rate, 4, 1, f) == 1 &&
              std::fwrite(&frameCount, 8, 1, f) == 1 && std::fwrite(&reserved, 8, 1, f) == 1;
    if (ok && frames > 0) {
        if (!r) {
            ok = std::fwrite(l, sizeof(float), static_cast<size_t>(frames), f) == static_cast<size_t>(frames);
        } else {
            std::vector<float> buf(4096 * 2);
            int64_t done = 0;
            while (ok && done < frames) {
                const int n = static_cast<int>(frames - done < 4096 ? frames - done : 4096);
                for (int i = 0; i < n; ++i) {
                    buf[2 * i] = l[done + i];
                    buf[2 * i + 1] = r[done + i];
                }
                ok = std::fwrite(buf.data(), sizeof(float), static_cast<size_t>(n) * 2, f) ==
                     static_cast<size_t>(n) * 2;
                done += n;
            }
        }
    }
    ok = (std::fclose(f) == 0) && ok;
    if (ok) ok = std::rename(tmp.c_str(), path.c_str()) == 0;
    if (!ok) std::remove(tmp.c_str());
    return ok;
}

}  // namespace engine
