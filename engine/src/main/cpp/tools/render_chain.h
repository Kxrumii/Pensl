// Render graf node dari argumen atau berkas teks, memakai renderOffline yang sama dengan ekspor.
#pragma once

#include <string>
#include <vector>

namespace tools {

// Tiap spesifikasi node berbentuk "nama" atau "nama:param=nilai,param=nilai". Parameter yang tidak disebut
// memakai bawaan. false (dengan alasan di `error`) bila nama tidak dikenal, masukan rusak, atau render gagal.
bool renderChain(const std::string& inputPcm, const std::string& outputWav, const std::vector<std::string>& nodes,
                 std::string& error);

// Graf bercabang dari teks, satu perintah per baris (# = komentar):
//   node <id> <nama>[:param=nilai,...]
//   edge <dari> <ke> [slot]
// Id 0 adalah sumber; harus ada tepat satu node "output".
bool renderGraphText(const std::string& inputPcm, const std::string& outputWav, const std::string& graphText,
                     std::string& error);

}  // namespace tools
