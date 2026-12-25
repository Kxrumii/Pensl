// Harness tes minimal untuk tes host (tanpa dependency). Tes didaftarkan lewat TEST(nama),
// dijalankan oleh test_main.cpp. Kegagalan dicetak dan membuat kode keluar non-nol.
#pragma once

#include <cmath>
#include <cstdio>
#include <functional>
#include <string>
#include <vector>

namespace testing {

struct Case {
    const char* name;
    std::function<void()> fn;
};

inline std::vector<Case>& registry() {
    static std::vector<Case> r;
    return r;
}

inline int& failures() {
    static int f = 0;
    return f;
}

struct Registrar {
    Registrar(const char* name, std::function<void()> fn) { registry().push_back({name, std::move(fn)}); }
};

inline void fail(const char* file, int line, const std::string& msg) {
    ++failures();
    std::fprintf(stderr, "  GAGAL %s:%d: %s\n", file, line, msg.c_str());
}

}  // namespace testing

#define TEST(name)                                                       \
    static void test_##name();                                           \
    static ::testing::Registrar registrar_##name(#name, test_##name);    \
    static void test_##name()

#define CHECK(cond)                                                          \
    do {                                                                     \
        if (!(cond)) ::testing::fail(__FILE__, __LINE__, "CHECK(" #cond ")"); \
    } while (0)

#define CHECK_EQ(a, b)                                                                          \
    do {                                                                                        \
        auto va_ = (a);                                                                         \
        auto vb_ = (b);                                                                         \
        if (!(va_ == vb_))                                                                      \
            ::testing::fail(__FILE__, __LINE__,                                                 \
                            std::string("CHECK_EQ(" #a ", " #b ") nilai: ") + std::to_string(va_) + \
                                " vs " + std::to_string(vb_));                                  \
    } while (0)

#define CHECK_NEAR(a, b, eps)                                                                    \
    do {                                                                                         \
        double va_ = (a);                                                                        \
        double vb_ = (b);                                                                        \
        if (!(std::fabs(va_ - vb_) <= (eps)))                                                    \
            ::testing::fail(__FILE__, __LINE__,                                                  \
                            std::string("CHECK_NEAR(" #a ", " #b ") nilai: ") + std::to_string(va_) + \
                                " vs " + std::to_string(vb_));                                   \
    } while (0)
