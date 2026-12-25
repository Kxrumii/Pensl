#pragma once

#include <atomic>
#include <cstdint>

#include "../core/spsc_queue.h"

namespace engine {

struct CallbackSample {
    int64_t startNs, wallNs, cpuNs, periodNs, idleNs;
    int frames;
    long voluntary, involuntary;  // -1 bila statistik thread tidak tersedia
};

struct CallbackWindow {
    int count = 0;
    int64_t frames = 0, totalWallNs = 0, totalCpuNs = 0;
    CallbackSample slowest{}, longestGap{};
};

// Satu produsen di thread Oboe, satu pembaca di thread kontrol.
class CallbackProbe {
public:
    void record(int64_t start, int64_t end, int64_t cpuStart, int64_t cpuEnd, int frames,
                long voluntary = -1, long involuntary = -1) {
        if (start <= 0 || end < start || cpuStart < 0 || cpuEnd < cpuStart || frames <= 0) {
            dropped_.fetch_add(1, std::memory_order_relaxed);
            previousStart_ = previousEnd_ = 0;
            return;
        }
        const CallbackSample sample{start, end - start, cpuEnd - cpuStart,
            previousStart_ ? start - previousStart_ : 0, previousEnd_ ? start - previousEnd_ : 0, frames,
            voluntary, involuntary};
        previousStart_ = start;
        previousEnd_ = end;
        if (!samples_.push(sample)) dropped_.fetch_add(1, std::memory_order_relaxed);
    }

    bool pop(CallbackSample& sample) { return samples_.pop(sample); }
    int dropped() const { return dropped_.load(std::memory_order_relaxed); }

    // Batasi waktu kerja thread kontrol walau produsen terus menulis.
    CallbackWindow drain() {
        CallbackWindow w;
        CallbackSample s{};
        while (w.count < kCapacity - 1 && pop(s)) {
            if (!w.count || s.wallNs > w.slowest.wallNs) w.slowest = s;
            if (!w.count || s.periodNs > w.longestGap.periodNs) w.longestGap = s;
            w.frames += s.frames;
            w.totalWallNs += s.wallNs;
            w.totalCpuNs += s.cpuNs;
            ++w.count;
        }
        return w;
    }

    // Hanya saat stream lama sudah ditutup dan stream baru belum dimulai.
    void reset() {
        CallbackSample s{};
        while (pop(s)) {}
        previousStart_ = previousEnd_ = 0;
        dropped_.store(0, std::memory_order_relaxed);
    }

private:
    static constexpr int kCapacity = 1024;
    SpscQueue<CallbackSample, kCapacity> samples_;
    std::atomic<int> dropped_{0};
    int64_t previousStart_ = 0, previousEnd_ = 0;
};

}  // namespace engine
