cmake_minimum_required(VERSION 3.22.1)
project("line_accel" LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

add_library(line_accel SHARED
    line_accel.cpp
)

# Common aggressive performance flags (binary size is not a constraint).
set(LINE_COMMON_FLAGS
    -O3
    -ffast-math
    -fvisibility=hidden
    -fvisibility-inlines-hidden
    -fno-rtti
    -fno-exceptions
    -fdata-sections
    -ffunction-sections
    -Wall
    -Wextra
)

# Architecture-specific SIMD tuning (NEON on ARM32, ASIMD on ARM64).
if(ANDROID_ABI STREQUAL "arm64-v8a")
    list(APPEND LINE_COMMON_FLAGS -march=armv8-a+simd)
    add_compile_definitions(LINE_ARCH_NAME="arm64-v8a" LINE_NEON_ENABLED=1)
elseif(ANDROID_ABI STREQUAL "armeabi-v7a")
    list(APPEND LINE_COMMON_FLAGS -march=armv7-a -mfpu=neon -mfloat-abi=softfp -marm)
    add_compile_definitions(LINE_ARCH_NAME="armeabi-v7a" LINE_NEON_ENABLED=1)
else()
    add_compile_definitions(LINE_ARCH_NAME="${ANDROID_ABI}" LINE_NEON_ENABLED=0)
endif()

target_compile_options(line_accel PRIVATE ${LINE_COMMON_FLAGS})

# Link-Time Optimization & Android 15 16KB ELF page alignment.
target_compile_options(line_accel PRIVATE
    $<$<CONFIG:Release>:-flto=full>
)

target_link_options(line_accel PRIVATE
    -Wl,-z,max-page-size=16384
    -Wl,--gc-sections
    -Wl,--icf=all
    $<$<CONFIG:Release>:-flto=full>
    $<$<CONFIG:Release>:-Wl,--strip-all>
)

find_library(log-lib log)
find_library(jnigraphics-lib jnigraphics)

target_link_libraries(line_accel
    ${log-lib}
    ${jnigraphics-lib}
)
