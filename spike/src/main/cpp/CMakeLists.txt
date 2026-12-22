cmake_minimum_required(VERSION 3.22.1)
project(spike LANGUAGES CXX)

# Build debug tetap dioptimasi supaya angka CPU tidak menyesatkan.
set(CMAKE_CXX_FLAGS_DEBUG "-O3")

find_package(oboe REQUIRED CONFIG)

add_library(spike SHARED spike_engine.cpp)
target_compile_features(spike PRIVATE cxx_std_17)
target_compile_options(spike PRIVATE -O3 -Wall -Wextra)
target_include_directories(spike PRIVATE
    third_party/signalsmith-stretch
    third_party/signalsmith-linear/include)
target_link_libraries(spike oboe::oboe log)
