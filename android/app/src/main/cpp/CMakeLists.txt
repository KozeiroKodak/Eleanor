cmake_minimum_required(VERSION 3.22.1)
project(eleanor_jni LANGUAGES C CXX)
# The test APK must benchmark optimized native code too; keep Java debuggability.
set(CMAKE_C_FLAGS_DEBUG "-O3 -g -DNDEBUG" CACHE STRING "" FORCE)
set(CMAKE_CXX_FLAGS_DEBUG "-O3 -g -DNDEBUG" CACHE STRING "" FORCE)
get_filename_component(LLAMA_SOURCE_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../../../../../vendor/llama.cpp" ABSOLUTE)
add_subdirectory("${CMAKE_CURRENT_SOURCE_DIR}/../../../../../brain/native" "${CMAKE_CURRENT_BINARY_DIR}/core")
add_library(eleanor SHARED bridge.cpp)
target_link_libraries(eleanor PRIVATE eleanor_core log)
