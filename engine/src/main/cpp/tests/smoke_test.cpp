// Tes asap: memastikan harness dan konstanta inti terpasang.
#include "../core/constants.h"
#include "test_harness.h"

TEST(smoke_constants) {
    CHECK_EQ(engine::kSampleRate, 48000);
    CHECK_EQ(engine::kMaxBlock, 1024);
}
