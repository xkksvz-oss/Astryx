#include <jni.h>
#include <atomic>
#include <cstdint>

namespace {
std::atomic<bool> g_ready{false};
std::atomic<std::uint64_t> g_frames{0};
std::atomic<std::int64_t> g_last_frame{0};
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_afterdarkz_astrx_runtime_AstryXNative_nativeInitialize(JNIEnv *, jclass) {
    g_frames.store(0, std::memory_order_relaxed);
    g_last_frame.store(0, std::memory_order_relaxed);
    g_ready.store(true, std::memory_order_release);
    return JNI_TRUE;
}

extern "C" JNIEXPORT void JNICALL
Java_com_afterdarkz_astrx_runtime_AstryXNative_nativeOnFrame(
        JNIEnv *, jclass, jlong frame_time_nanos) {
    if (!g_ready.load(std::memory_order_acquire)) return;
    g_last_frame.store(static_cast<std::int64_t>(frame_time_nanos),
                       std::memory_order_relaxed);
    g_frames.fetch_add(1, std::memory_order_relaxed);
}

extern "C" JNIEXPORT void JNICALL
Java_com_afterdarkz_astrx_runtime_AstryXNative_nativeShutdown(JNIEnv *, jclass) {
    g_ready.store(false, std::memory_order_release);
}
