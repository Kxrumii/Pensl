cmake_minimum_required(VERSION 3.22)
project(voca_engine LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
# Build debug tetap -O3: tes real-time dan paritas harus mewakili kode rilis.
set(CMAKE_CXX_FLAGS_DEBUG "-O3")

option(ENGINE_BUILD_TESTS "Bangun tes host (tanpa Android)" OFF)
set(ENGINE_SANITIZE "" CACHE STRING "Sanitizer untuk tes host: address,undefined atau thread")

# Inti platform-netral. Daftar sumber bertambah di tiap task.
set(ENGINE_CORE_SOURCES
    engine/engine_core.cpp
    graph/compiled_graph.cpp
    graph/graph_desc.cpp
    dsp/biquad.cpp
    dsp/fdn_reverb.cpp
    dsp/granular_pitch.cpp
    dsp/stretch_pitch.cpp
    analysis/analyzer.cpp
    graph/node_registry.cpp
    graph/nodes/gain.cpp
    graph/nodes/pan.cpp
    graph/nodes/mix.cpp
    graph/nodes/delay.cpp
    graph/nodes/hpf.cpp
    graph/nodes/eq3.cpp
    graph/nodes/expander.cpp
    graph/nodes/deesser.cpp
    graph/nodes/compressor.cpp
    graph/nodes/limiter.cpp
    graph/nodes/saturation.cpp
    graph/nodes/tremolo.cpp
    graph/nodes/filter.cpp
    graph/nodes/chorus.cpp
    graph/nodes/doubler.cpp
    graph/nodes/reverb.cpp
    graph/nodes/pitch.cpp
    graph/nodes/shimmer.cpp
    graph/nodes/phaser.cpp
    graph/nodes/flanger.cpp
    graph/nodes/vibrato.cpp
    graph/nodes/width.cpp
    graph/nodes/bitcrusher.cpp
    graph/nodes/eq5.cpp
    io/chunked_file_source.cpp
    offline/offline_renderer.cpp
    offline/master.cpp
    offline/wav_float_sink.cpp
    dsp/resampler.cpp
)
add_library(engine_core STATIC ${ENGINE_CORE_SOURCES})
# Signalsmith Stretch dan Linear (header-only, MIT); hanya dipakai dsp/stretch_pitch.cpp.
target_include_directories(engine_core SYSTEM PRIVATE
    third_party/signalsmith-stretch
    third_party/signalsmith-linear/include)
target_include_directories(engine_core PUBLIC ${CMAKE_CURRENT_SOURCE_DIR})
# Offset berkas 64-bit juga di ABI 32-bit (pread/fstat pada cache PCM > 2 GiB).
target_compile_definitions(engine_core PUBLIC _FILE_OFFSET_BITS=64)
# Determinisme: tanpa fused multiply-add liar dan tanpa -ffast-math, supaya hasil tidak bergantung
# pada ukuran blok atau jalur vektor vs skalar.
target_compile_options(engine_core PUBLIC -O3 -Wall -Wextra -ffp-contract=off)

# LAME 3.100 (LGPL, D-087): pustaka bersama terpisah supaya bisa diganti; lihat third_party/README.md.
file(GLOB LAME_SOURCES CONFIGURE_DEPENDS third_party/lame/libmp3lame/*.c)
add_library(mp3lame SHARED ${LAME_SOURCES})
target_include_directories(mp3lame
    PRIVATE third_party/lame third_party/lame/libmp3lame
    PUBLIC third_party/lame/include)
target_compile_definitions(mp3lame PRIVATE HAVE_CONFIG_H)
target_compile_options(mp3lame PRIVATE -O3 -w)
target_link_libraries(mp3lame PRIVATE m)

if(ANDROID)
    find_package(oboe REQUIRED CONFIG)
    add_library(engine SHARED jni/engine_jni.cpp jni/mp3_jni.cpp io/oboe_output.cpp io/mp3_stream.cpp)
    option(ENGINE_PROFILE_CALLBACKS "Profil CPU callback untuk pengujian debug" OFF)
    if(ENGINE_PROFILE_CALLBACKS AND CMAKE_BUILD_TYPE STREQUAL "Debug")
        target_compile_definitions(engine PRIVATE ENGINE_PROFILE_CALLBACKS)
    endif()
    target_link_libraries(engine PRIVATE engine_core mp3lame oboe::oboe log)
endif()

if(ENGINE_BUILD_TESTS AND NOT ANDROID)
    enable_testing()
    file(GLOB ENGINE_TEST_SOURCES CONFIGURE_DEPENDS tests/*.cpp)
    add_executable(engine_tests ${ENGINE_TEST_SOURCES} tools/render_chain.cpp io/mp3_stream.cpp)
    target_link_libraries(engine_tests PRIVATE engine_core mp3lame)
    # Alat render host untuk file dengar; tidak ikut ke .so Android.
    add_executable(engine_render tools/engine_render.cpp tools/render_chain.cpp)
    target_link_libraries(engine_render PRIVATE engine_core)
    if(ENGINE_SANITIZE)
        target_link_options(engine_render PRIVATE -fsanitize=${ENGINE_SANITIZE})
    endif()
    # Vektor emas paritas (dibuat GoldenVectorsTest dari :dsp).
    target_compile_definitions(engine_tests PRIVATE ENGINE_GOLDEN_DIR="${CMAKE_CURRENT_SOURCE_DIR}/tests/golden")
    find_package(Threads REQUIRED)
    target_link_libraries(engine_tests PRIVATE Threads::Threads)
    if(ENGINE_SANITIZE)
        target_compile_options(engine_core PUBLIC -fsanitize=${ENGINE_SANITIZE} -fno-omit-frame-pointer)
        target_link_options(engine_tests PRIVATE -fsanitize=${ENGINE_SANITIZE})
        # Tanpa ini UBSan hanya mencetak peringatan dan proses tetap keluar dengan kode 0, jadi CI tetap hijau.
        if(ENGINE_SANITIZE MATCHES "undefined")
            target_compile_options(engine_core PUBLIC -fno-sanitize-recover=undefined)
            target_link_options(engine_tests PRIVATE -fno-sanitize-recover=undefined)
        endif()
    endif()
    add_test(NAME engine_tests COMMAND engine_tests)
endif()
