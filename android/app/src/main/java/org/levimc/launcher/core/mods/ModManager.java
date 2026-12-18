package org.levimc.launcher.core.mods;

/**
 * JNI compatibility surface for Preloader's native mod loader.
 * These declarations intentionally match the pinned Preloader JNI symbols.
 */
public final class ModManager {
    private ModManager() {}

    public static native boolean nativeLoadMod(String libraryPath, Mod mod);
    public static native boolean nativeLoadMod(String libraryPath, String modRootPath, Mod mod);
    public static native void nativeEnableLoadedMods();
    public static native void nativeDisableAndUnloadLoadedMods();
}
