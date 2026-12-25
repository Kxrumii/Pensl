#include <thread>

#include "test_harness.h"
#include "../io/callback_probe.h"

using namespace engine;

TEST(callback_probe_preserves_paired_times_and_actual_frames) {
    CallbackProbe probe;
    CallbackSample s{};
    probe.record(1000000, 2000000, 100000, 900000, 256);
    probe.record(6500000, 54500000, 900000, 2900000, 128);
    CHECK(probe.pop(s));
    CHECK_EQ(s.periodNs, 0);
    CHECK_EQ(s.frames, 256);
    CHECK(probe.pop(s));
    CHECK_EQ(s.periodNs, 5500000);
    CHECK_EQ(s.idleNs, 4500000);
    CHECK_EQ(s.wallNs, 48000000);
    CHECK_EQ(s.cpuNs, 2000000);
    CHECK_EQ(s.frames, 128);
    CHECK(!probe.pop(s));
}

TEST(callback_probe_counts_missing_samples_and_resets_on_stream_change) {
    CallbackProbe probe;
    CallbackSample s{};
    probe.record(0, 30, 1, 3, 256);
    probe.record(1, 30, 5, 2, 256);
    CHECK_EQ(probe.dropped(), 2);
    for (int i = 1; i <= 1024; ++i) probe.record(i * 10, i * 10 + 5, 2, 3, 256);
    CHECK_EQ(probe.dropped(), 3);
    probe.reset();
    CHECK_EQ(probe.dropped(), 0);
    CHECK(!probe.pop(s));
    probe.record(99999, 100000, 1, 2, 256);
    CHECK(probe.pop(s));
    CHECK_EQ(s.periodNs, 0);
}

TEST(callback_probe_reports_cpu_for_the_slowest_callback_and_separate_entry_gap) {
    CallbackProbe probe;
    probe.record(10, 200, 1, 3, 256, 0, 2);
    probe.record(400, 430, 3, 32, 128);
    const auto window = probe.drain();
    CHECK_EQ(window.count, 2);
    CHECK_EQ(window.frames, 384);
    CHECK_EQ(window.slowest.wallNs, 190);
    CHECK_EQ(window.slowest.cpuNs, 2);
    CHECK_EQ(window.slowest.involuntary, 2);
    CHECK_EQ(window.slowest.voluntary, 0);
    CHECK_EQ(window.longestGap.startNs, 400);
    CHECK_EQ(window.longestGap.periodNs, 390);
    CHECK_EQ(window.longestGap.idleNs, 200);
    CHECK_EQ(window.totalWallNs, 220);
    CHECK_EQ(window.totalCpuNs, 31);
    CHECK_EQ(probe.drain().count, 0);
}

TEST(callback_probe_accounts_for_all_samples_during_concurrent_drain) {
    CallbackProbe probe;
    constexpr int count = 100000;
    std::atomic<bool> finished{false};
    std::thread producer([&] {
        for (int64_t i = 1; i <= count; ++i) probe.record(i * 10, i * 10 + 5, 2, 6, 256);
        finished.store(true, std::memory_order_release);
    });
    int received = 0;
    do {
        auto window = probe.drain();
        CHECK_EQ(window.frames, window.count * 256);
        CHECK_EQ(window.totalWallNs, window.count * 5);
        CHECK_EQ(window.totalCpuNs, window.count * 4);
        received += window.count;
    } while (!finished.load(std::memory_order_acquire));
    producer.join();
    received += probe.drain().count;
    CHECK_EQ(received + probe.dropped(), count);
}
