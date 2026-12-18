cmake_minimum_required(VERSION 3.22.1)
project(astryx_runtime LANGUAGES CXX)

add_library(astryx_runtime SHARED astryx_runtime.cpp)
target_compile_features(astryx_runtime PRIVATE cxx_std_17)
target_compile_options(astryx_runtime PRIVATE -Wall -Wextra -Werror)
find_library(android-log log)
target_link_libraries(astryx_runtime PRIVATE ${android-log})
