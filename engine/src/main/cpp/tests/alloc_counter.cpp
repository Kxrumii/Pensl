#include "alloc_counter.h"

#include <cstdlib>
#include <new>

namespace testing {

std::atomic<bool> g_counting{false};
std::atomic<long> g_allocs{0};

}  // namespace testing

// GCC salah mengira pasangan new/delete pengganti ini tidak cocok (new memakai malloc, delete memakai free).
#pragma GCC diagnostic push
#pragma GCC diagnostic ignored "-Wmismatched-new-delete"
void* operator new(std::size_t size) {
    if (testing::g_counting.load(std::memory_order_relaxed)) testing::g_allocs.fetch_add(1, std::memory_order_relaxed);
    if (void* p = std::malloc(size ? size : 1)) return p;
    throw std::bad_alloc();
}
void operator delete(void* p) noexcept { std::free(p); }
void operator delete(void* p, std::size_t) noexcept { std::free(p); }
#pragma GCC diagnostic pop
