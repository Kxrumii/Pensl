// Antrean lock-free untuk satu produsen dan satu konsumen. Tanpa alokasi setelah konstruksi.
// Kapasitas efektif N-1 item; N harus pangkat dua.
#pragma once

#include <atomic>
#include <cstddef>

namespace engine {

template <class T, size_t N>
class SpscQueue {
    static_assert(N >= 2 && (N & (N - 1)) == 0, "N harus pangkat dua");

public:
    bool push(const T& item) {
        const size_t t = tail_.load(std::memory_order_relaxed);
        const size_t next = (t + 1) & kMask;
        if (next == head_.load(std::memory_order_acquire)) return false;  // penuh
        buf_[t] = item;
        tail_.store(next, std::memory_order_release);
        return true;
    }

    // Sisi produsen: true bila push berikutnya pasti berhasil (konsumen hanya bisa menambah ruang).
    bool canPush() const {
        const size_t t = tail_.load(std::memory_order_relaxed);
        return ((t + 1) & kMask) != head_.load(std::memory_order_acquire);
    }

    bool pop(T& out) {
        const size_t h = head_.load(std::memory_order_relaxed);
        if (h == tail_.load(std::memory_order_acquire)) return false;  // kosong
        out = buf_[h];
        head_.store((h + 1) & kMask, std::memory_order_release);
        return true;
    }

private:
    static constexpr size_t kMask = N - 1;
    static constexpr size_t kCacheLine = 64;

    // Indeks dipisah satu cache line supaya produsen dan konsumen tidak saling mengganggu.
    alignas(kCacheLine) std::atomic<size_t> head_{0};
    alignas(kCacheLine) std::atomic<size_t> tail_{0};
    alignas(kCacheLine) T buf_[N];
};

}  // namespace engine
