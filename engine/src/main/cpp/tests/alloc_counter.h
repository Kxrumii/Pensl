// Penghitung alokasi untuk tes "tanpa alokasi di jalur audio": hanya menghitung saat g_counting menyala.
#pragma once

#include <atomic>

namespace testing {

extern std::atomic<bool> g_counting;
extern std::atomic<long> g_allocs;

}  // namespace testing
