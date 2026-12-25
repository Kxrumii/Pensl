#include <cstdio>

#include "test_harness.h"

int main() {
    int total = 0;
    int failed = 0;
    for (const auto& c : testing::registry()) {
        const int before = testing::failures();
        std::printf("[ JALAN ] %s\n", c.name);
        c.fn();
        ++total;
        if (testing::failures() != before) {
            ++failed;
            std::printf("[ GAGAL ] %s\n", c.name);
        } else {
            std::printf("[  LULUS ] %s\n", c.name);
        }
    }
    std::printf("%d tes, %d gagal\n", total, failed);
    return failed == 0 ? 0 : 1;
}
