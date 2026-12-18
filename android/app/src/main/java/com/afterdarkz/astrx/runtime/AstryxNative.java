package com.afterdarkz.astrx.runtime;

final class AstryxNative {
    private static boolean available;

    static {
        try {
            System.loadLibrary("astryx_runtime");
            available = true;
        } catch (UnsatisfiedLinkError | SecurityException error) {
            available = false;
            android.util.Log.e("ASTRYX", "Native runtime could not be loaded", error);
        }
    }

    private AstryxNative() {}

    static boolean initialize() {
        return available && nativeInitialize();
    }

    static void onFrame(long frameTimeNanos) {
        if (available) nativeOnFrame(frameTimeNanos);
    }

    static void shutdown() {
        if (available) nativeShutdown();
    }

    private static native boolean nativeInitialize();
    private static native void nativeOnFrame(long frameTimeNanos);
    private static native void nativeShutdown();
}
