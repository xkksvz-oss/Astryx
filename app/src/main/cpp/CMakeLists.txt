cmake_minimum_required(VERSION 3.22.1)
project(sirius_native LANGUAGES CXX)

add_library(
    sirius_native
    SHARED
    sirius_native.cpp
)

target_compile_features(sirius_native PRIVATE cxx_std_17)

find_library(android_log_lib log)

target_link_libraries(
    sirius_native
    ${android_log_lib}
)
