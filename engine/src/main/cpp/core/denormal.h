// Flush-to-zero per thread. Bilangan denormal membuat CPU sangat lambat dan hasilnya berbeda antara
// jalur dengan dan tanpa flush, jadi setiap thread yang memanggil renderBlock memasangnya.
#pragma once

#include <cstdint>

#if defined(__x86_64__) || defined(__i386__) || defined(_M_X64)
#include <xmmintrin.h>
#endif

namespace engine {

class ScopedFlushToZero {
public:
    ScopedFlushToZero() {
#if defined(__aarch64__)
        std::uint64_t fpcr;
        asm volatile("mrs %0, fpcr" : "=r"(fpcr));
        saved_ = fpcr;
        asm volatile("msr fpcr, %0" : : "r"(fpcr | (1ULL << 24)));  // bit 24: FZ
#elif defined(__x86_64__) || defined(__i386__) || defined(_M_X64)
        saved_ = _mm_getcsr();
        _mm_setcsr(saved_ | 0x8040u);  // FTZ (bit 15) dan DAZ (bit 6)
#endif
    }

    ~ScopedFlushToZero() {
#if defined(__aarch64__)
        asm volatile("msr fpcr, %0" : : "r"(saved_));
#elif defined(__x86_64__) || defined(__i386__) || defined(_M_X64)
        _mm_setcsr(static_cast<unsigned int>(saved_));
#endif
    }

    ScopedFlushToZero(const ScopedFlushToZero&) = delete;
    ScopedFlushToZero& operator=(const ScopedFlushToZero&) = delete;

private:
    // Arsitektur lain (mis. armeabi-v7a): tidak berbuat apa-apa.
    [[maybe_unused]] std::uint64_t saved_ = 0;
};

}  // namespace engine
