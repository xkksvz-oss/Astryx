package org.levimc.launcher.core.mods.inbuilt;

/**
 * JNI surface matching Preloader's registered module/config/draw-command API.
 * The ASTRYX UI calls these wrappers; native implementations live in libpreloader.so.
 */
public final class ExternalModBridge {
    private ExternalModBridge() {}

    private static native int nativeGetExternalModCount();
    private static native String nativeGetExternalModInfo(int index);
    private static native String nativeGetExternalModsInfo();
    private static native String nativeGetExternalModConfigSchema(String moduleId);
    private static native long nativeGetExternalModConfigSchemaRevision(String moduleId);
    private static native void nativeToggleExternalMod(String moduleId, boolean enabled);
    private static native void nativeSetExternalModConfig(String moduleId, String key, String value);
    private static native int nativeGetExternalButtonCount();
    private static native String nativeGetExternalButtonInfo(int index);
    private static native byte[] nativeGetExternalButtonIconBytes(String buttonId, int width, int height, boolean active);
    private static native void nativeDispatchExternalButtonEvent(String buttonId, int event, float value);
    private static native void nativeSetHudSurfaceSize(float width, float height);
    private static native long nativeGetDrawCommandsRevision();
    private static native Object[] nativeGetDrawCommands();
    public static native byte[] nativeGetRegisteredFontBytes(String fontId);
    public static native Object[] nativeGetRegisteredImage(String imageId);

    public static String getExternalModsInfo() {
        try { return nativeGetExternalModsInfo(); }
        catch (UnsatisfiedLinkError error) { return "[]"; }
    }

    public static int getExternalModCount() {
        try { return nativeGetExternalModCount(); }
        catch (UnsatisfiedLinkError error) { return 0; }
    }

    public static String getExternalModInfo(int index) {
        try { return nativeGetExternalModInfo(index); }
        catch (UnsatisfiedLinkError error) { return "{}"; }
    }

    public static String getExternalModConfigSchema(String moduleId) {
        try { return nativeGetExternalModConfigSchema(moduleId); }
        catch (UnsatisfiedLinkError error) { return null; }
    }

    public static long getExternalModConfigSchemaRevision(String moduleId) {
        try { return nativeGetExternalModConfigSchemaRevision(moduleId); }
        catch (UnsatisfiedLinkError error) { return 0L; }
    }

    public static void toggleExternalMod(String moduleId, boolean enabled) {
        try { nativeToggleExternalMod(moduleId, enabled); }
        catch (UnsatisfiedLinkError ignored) {}
    }

    public static void setExternalModConfig(String moduleId, String key, String value) {
        try { nativeSetExternalModConfig(moduleId, key, value); }
        catch (UnsatisfiedLinkError ignored) {}
    }

    public static int getExternalButtonCount() {
        try { return nativeGetExternalButtonCount(); }
        catch (UnsatisfiedLinkError error) { return 0; }
    }

    public static String getExternalButtonInfo(int index) {
        try { return nativeGetExternalButtonInfo(index); }
        catch (UnsatisfiedLinkError error) { return "{}"; }
    }

    public static byte[] getExternalButtonIconBytes(String buttonId, int width, int height, boolean active) {
        try { return nativeGetExternalButtonIconBytes(buttonId, width, height, active); }
        catch (UnsatisfiedLinkError error) { return null; }
    }

    public static void dispatchExternalButtonEvent(String buttonId, int event, float value) {
        try { nativeDispatchExternalButtonEvent(buttonId, event, value); }
        catch (UnsatisfiedLinkError ignored) {}
    }

    public static void setHudSurfaceSize(float width, float height) {
        try { nativeSetHudSurfaceSize(width, height); }
        catch (UnsatisfiedLinkError ignored) {}
    }

    public static long getDrawCommandsRevision() {
        try { return nativeGetDrawCommandsRevision(); }
        catch (UnsatisfiedLinkError error) { return -1L; }
    }

    public static Object[] getDrawCommands() {
        try { return nativeGetDrawCommands(); }
        catch (UnsatisfiedLinkError error) { return null; }
    }
}
