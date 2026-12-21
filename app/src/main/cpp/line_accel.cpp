#include <jni.h>
#include <unistd.h>

#include <algorithm>
#include <cstdint>
#include <cstdio>
#include <cstring>
#include <vector>

#if defined(__ARM_NEON) || defined(__aarch64__)
#include <arm_neon.h>
#define LINE_HAS_NEON 1
#else
#define LINE_HAS_NEON 0
#endif

#ifndef LINE_ARCH_NAME
#if defined(__aarch64__)
#define LINE_ARCH_NAME "arm64-v8a"
#elif defined(__arm__)
#define LINE_ARCH_NAME "armeabi-v7a"
#else
#define LINE_ARCH_NAME "unknown"
#endif
#endif

namespace {

inline void addPixel(uint32_t argb, uint32_t& a, uint32_t& r, uint32_t& g, uint32_t& b) noexcept {
    a += (argb >> 24) & 0xFFu;
    r += (argb >> 16) & 0xFFu;
    g += (argb >> 8) & 0xFFu;
    b += argb & 0xFFu;
}

inline void subPixel(uint32_t argb, uint32_t& a, uint32_t& r, uint32_t& g, uint32_t& b) noexcept {
    a -= (argb >> 24) & 0xFFu;
    r -= (argb >> 16) & 0xFFu;
    g -= (argb >> 8) & 0xFFu;
    b -= argb & 0xFFu;
}

#if LINE_HAS_NEON
// NEON-accelerated channel blending helper used for the final pass smoothing / saturation boost.
inline void boostSaturationNeon(uint32_t* pixels, size_t count) noexcept {
    // Process 4 pixels per iteration using ARM NEON 128-bit lanes.
    size_t i = 0;
    const uint16x8_t zero16 = vdupq_n_u16(0);
    const uint16x8_t max16 = vdupq_n_u16(255);

    for (; i + 4 <= count; i += 4) {
        uint8x16_t raw = vld1q_u8(reinterpret_cast<const uint8_t*>(pixels + i));
        // De-interleave BGRA/ARGB bytes (little-endian int32 ARGB sits in memory as B, G, R, A).
        uint8x8_t lo = vget_low_u8(raw);
        uint8x8_t hi = vget_high_u8(raw);

        uint16x8_t lo16 = vmovl_u8(lo);
        uint16x8_t hi16 = vmovl_u8(hi);

        // Mild brightness lift (+4 clamped) on RGB channels to prevent muddy blurred previews.
        const uint16x8_t lift = {4, 4, 4, 0, 4, 4, 4, 0};
        lo16 = vminq_u16(vmaxq_u16(vaddq_u16(lo16, lift), zero16), max16);
        hi16 = vminq_u16(vmaxq_u16(vaddq_u16(hi16, lift), zero16), max16);

        uint8x16_t out = vcombine_u8(vqmovn_u16(lo16), vqmovn_u16(hi16));
        vst1q_u8(reinterpret_cast<uint8_t*>(pixels + i), out);
    }

    for (; i < count; ++i) {
        uint32_t p = pixels[i];
        uint32_t a = (p >> 24) & 0xFFu;
        uint32_t r = std::min(255u, ((p >> 16) & 0xFFu) + 4u);
        uint32_t g = std::min(255u, ((p >> 8) & 0xFFu) + 4u);
        uint32_t b = std::min(255u, (p & 0xFFu) + 4u);
        pixels[i] = (a << 24) | (r << 16) | (g << 8) | b;
    }
}
#endif

void horizontalBoxBlur(
    const uint32_t* src,
    uint32_t* dst,
    int width,
    int height,
    int radius
) noexcept {
    const int div = radius * 2 + 1;
    // Fixed-point reciprocal for fast division inside hot loop.
    const uint32_t inv = (1u << 16) / static_cast<uint32_t>(div);

    for (int y = 0; y < height; ++y) {
        const uint32_t* rowSrc = src + y * width;
        uint32_t* rowDst = dst + y * width;

        uint32_t sumA = 0, sumR = 0, sumG = 0, sumB = 0;
        for (int i = -radius; i <= radius; ++i) {
            const int x = std::clamp(i, 0, width - 1);
            addPixel(rowSrc[x], sumA, sumR, sumG, sumB);
        }

        for (int x = 0; x < width; ++x) {
            const uint32_t a = (sumA * inv) >> 16;
            const uint32_t r = (sumR * inv) >> 16;
            const uint32_t g = (sumG * inv) >> 16;
            const uint32_t b = (sumB * inv) >> 16;
            rowDst[x] = (a << 24) | (r << 16) | (g << 8) | b;

            const int removeX = std::max(0, x - radius);
            const int addX = std::min(width - 1, x + radius + 1);
            subPixel(rowSrc[removeX], sumA, sumR, sumG, sumB);
            addPixel(rowSrc[addX], sumA, sumR, sumG, sumB);
        }
    }
}

void verticalBoxBlur(
    const uint32_t* src,
    uint32_t* dst,
    int width,
    int height,
    int radius
) noexcept {
    const int div = radius * 2 + 1;
    const uint32_t inv = (1u << 16) / static_cast<uint32_t>(div);

    for (int x = 0; x < width; ++x) {
        uint32_t sumA = 0, sumR = 0, sumG = 0, sumB = 0;
        for (int i = -radius; i <= radius; ++i) {
            const int y = std::clamp(i, 0, height - 1);
            addPixel(src[y * width + x], sumA, sumR, sumG, sumB);
        }

        for (int y = 0; y < height; ++y) {
            const uint32_t a = (sumA * inv) >> 16;
            const uint32_t r = (sumR * inv) >> 16;
            const uint32_t g = (sumG * inv) >> 16;
            const uint32_t b = (sumB * inv) >> 16;
            dst[y * width + x] = (a << 24) | (r << 16) | (g << 8) | b;

            const int removeY = std::max(0, y - radius);
            const int addY = std::min(height - 1, y + radius + 1);
            subPixel(src[removeY * width + x], sumA, sumR, sumG, sumB);
            addPixel(src[addY * width + x], sumA, sumR, sumG, sumB);
        }
    }
}

// Murmur3-style 64-bit avalanche mix for uniform avatar accent assignment.
inline uint64_t splitMix64(uint64_t x) noexcept {
    x += 0x9e3779b97f4a7c15ULL;
    x = (x ^ (x >> 30)) * 0xbf58476d1ce4e5b9ULL;
    x = (x ^ (x >> 27)) * 0x94d049bb133111ebULL;
    return x ^ (x >> 31);
}

}  // namespace

extern "C" JNIEXPORT void JNICALL
Java_com_linegram_android_nativeaccel_NativeAccel_nativeFastBoxBlurArgb(
    JNIEnv* env,
    jclass /*clazz*/,
    jintArray pixels,
    jint width,
    jint height,
    jint radius
) {
    if (pixels == nullptr || width <= 0 || height <= 0 || radius <= 0) {
        return;
    }

    const int safeRadius = std::min(radius, 32);
    const size_t totalPixels = static_cast<size_t>(width) * static_cast<size_t>(height);
    if (static_cast<size_t>(env->GetArrayLength(pixels)) < totalPixels) {
        return;
    }

    // Use GetPrimitiveArrayCritical for zero-copy in-place mutation on ART.
    jboolean isCopy = JNI_FALSE;
    auto* rawPixels = static_cast<uint32_t*>(env->GetPrimitiveArrayCritical(pixels, &isCopy));
    if (rawPixels == nullptr) {
        return;
    }

    std::vector<uint32_t> scratch(totalPixels);
    // Two separable passes approximate a Gaussian blur cleanly for TDLib Minithumbnails.
    horizontalBoxBlur(rawPixels, scratch.data(), width, height, safeRadius);
    verticalBoxBlur(scratch.data(), rawPixels, width, height, safeRadius);

    horizontalBoxBlur(rawPixels, scratch.data(), width, height, safeRadius);
    verticalBoxBlur(scratch.data(), rawPixels, width, height, safeRadius);

#if LINE_HAS_NEON
    boostSaturationNeon(rawPixels, totalPixels);
#endif

    env->ReleasePrimitiveArrayCritical(pixels, rawPixels, 0);
}

extern "C" JNIEXPORT jint JNICALL
Java_com_linegram_android_nativeaccel_NativeAccel_nativeComputeAccentIndex(
    JNIEnv* /*env*/,
    jclass /*clazz*/,
    jlong chatId,
    jint paletteSize
) {
    if (paletteSize <= 0) {
        return 0;
    }
    const uint64_t hash = splitMix64(static_cast<uint64_t>(chatId));
    return static_cast<jint>(hash % static_cast<uint64_t>(paletteSize));
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_linegram_android_nativeaccel_NativeAccel_nativeGetRuntimeInfo(
    JNIEnv* env,
    jclass /*clazz*/
) {
    const long cores = sysconf(_SC_NPROCESSORS_ONLN);
    const char* optMode =
#ifdef NDEBUG
        "-O3 + Full LTO + 16KB Page";
#else
        "Debug (O3 + 16KB Page)";
#endif
    const char* simdMode = LINE_HAS_NEON ? "NEON SIMD Active" : "Scalar Fallback";

    char buffer[160];
    std::snprintf(
        buffer,
        sizeof(buffer),
        "ABI: %s | %s | %s | Cores: %ld",
        LINE_ARCH_NAME,
        simdMode,
        optMode,
        cores > 0 ? cores : 1L
    );
    return env->NewStringUTF(buffer);
}
