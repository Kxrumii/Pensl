// Tes primitif real-time: SmoothedValue, SpscQueue, sanitizeParam, ScopedFlushToZero.
#include <atomic>
#include <cmath>
#include <thread>

#include "../core/constants.h"
#include "../core/denormal.h"
#include "../core/param_util.h"
#include "../core/smoothed_value.h"
#include "../core/spsc_queue.h"
#include "test_harness.h"

TEST(smoothed_reaches_target_in_ramp) {
    engine::SmoothedValue v;
    v.reset(0.0f);
    v.setTarget(1.0f, 480);
    CHECK(v.isRamping());
    float prev = 0.0f;
    float last = 0.0f;
    for (int i = 0; i < 480; ++i) {
        last = v.next();
        CHECK(last >= prev);
        CHECK(last - prev <= 1.0f / 480.0f + 1e-6f);
        prev = last;
    }
    CHECK(last == 1.0f);  // tepat, tanpa sisa pembulatan
    CHECK(!v.isRamping());
    CHECK(v.next() == 1.0f);
}

TEST(smoothed_retarget_mid_ramp_continues) {
    engine::SmoothedValue v;
    v.reset(0.0f);
    v.setTarget(1.0f, 480);
    float cur = 0.0f;
    for (int i = 0; i < 100; ++i) cur = v.next();
    v.setTarget(0.2f, 480);
    const float next = v.next();
    const float delta = std::fabs(0.2f - cur);
    CHECK(std::fabs(next - cur) <= delta / 480.0f + 1e-6f);
    CHECK(v.target() == 0.2f);
    float last = next;
    for (int i = 0; i < 479; ++i) last = v.next();
    CHECK(last == 0.2f);
}

TEST(smoothed_zero_ramp_jumps) {
    engine::SmoothedValue v;
    v.reset(0.0f);
    v.setTarget(0.5f, 0);
    CHECK(v.next() == 0.5f);
    CHECK(!v.isRamping());
}

TEST(spsc_capacity_and_order) {
    engine::SpscQueue<int, 8> q;
    int pushed = 0;
    while (q.push(pushed)) ++pushed;
    CHECK_EQ(pushed, 7);  // N-1 item
    for (int i = 0; i < pushed; ++i) {
        int out = -1;
        CHECK(q.pop(out));
        CHECK_EQ(out, i);
    }
    int out = -1;
    CHECK(!q.pop(out));
    // Setelah kosong, bisa diisi lagi (indeks melingkar).
    for (int round = 0; round < 20; ++round) {
        CHECK(q.push(round));
        int v = -1;
        CHECK(q.pop(v));
        CHECK_EQ(v, round);
    }
}

TEST(spsc_two_threads) {
    constexpr int kCount = 1000000;
    engine::SpscQueue<int, 1024> q;
    std::atomic<int> errors{0};
    std::thread producer([&] {
        for (int i = 0; i < kCount; ++i) {
            while (!q.push(i)) std::this_thread::yield();
        }
    });
    std::thread consumer([&] {
        for (int i = 0; i < kCount; ++i) {
            int v = -1;
            while (!q.pop(v)) std::this_thread::yield();
            if (v != i) errors.fetch_add(1);
        }
    });
    producer.join();
    consumer.join();
    CHECK_EQ(errors.load(), 0);
}

TEST(sanitize_param) {
    const float inf = std::numeric_limits<float>::infinity();
    CHECK(engine::sanitizeParam(std::nanf(""), 0.0f, 1.0f, 0.25f) == 0.25f);
    CHECK(engine::sanitizeParam(inf, 0.0f, 1.0f, 0.25f) == 1.0f);
    CHECK(engine::sanitizeParam(-inf, 0.0f, 1.0f, 0.25f) == 0.0f);
    CHECK(engine::sanitizeParam(-5.0f, 0.0f, 1.0f, 0.25f) == 0.0f);
    CHECK(engine::sanitizeParam(7.0f, 0.0f, 1.0f, 0.25f) == 1.0f);
    CHECK(engine::sanitizeParam(0.4f, 0.0f, 1.0f, 0.25f) == 0.4f);
}

TEST(scoped_ftz_flushes_denormals_and_restores) {
    // Thread terpisah supaya register floating point thread tes lain tidak terpengaruh.
    float inside = -1.0f;
    float outside = -1.0f;
    std::thread t([&] {
        volatile float d = 1e-39f;  // denormal
        {
            engine::ScopedFlushToZero ftz;
            volatile float r = d * 0.5f;
            inside = r;
        }
        volatile float r2 = d * 0.5f;
        outside = r2;
    });
    t.join();
    CHECK(inside == 0.0f);
    CHECK(outside != 0.0f);  // flag dikembalikan: hasil denormal tetap ada
}

TEST(spsc_can_push_reports_space) {
    engine::SpscQueue<int, 4> q;
    CHECK(q.canPush());
    CHECK(q.push(1));
    CHECK(q.push(2));
    CHECK(q.canPush());
    CHECK(q.push(3));
    CHECK(!q.canPush());  // penuh (N-1 = 3 item)
    CHECK(!q.push(4));
    int out = 0;
    CHECK(q.pop(out));
    CHECK(q.canPush());
}

// Ramp panjang pada nilai besar (mis. panjang jalur reverb dalam sampel) tidak boleh menumpuk pembulatan lalu
// melompat di sampel terakhir.
TEST(smoothed_long_ramp_has_no_jump_at_the_end) {
    // Panjang jalur reverb pada size 0 ke size 1.
    const float from = 429.9f, to = 4754.9f;
    const float step = (to - from) / 9600.0f;
    engine::SmoothedValue v;
    v.reset(from);
    v.setTarget(to, 9600);
    float prev = from, worst = 0.0f;
    for (int i = 0; i < 9600; ++i) {
        const float now = v.next();
        worst = std::fmax(worst, std::fabs((now - prev) - step));
        prev = now;
    }
    CHECK(worst < 0.01f);
    CHECK(prev == to);
}
