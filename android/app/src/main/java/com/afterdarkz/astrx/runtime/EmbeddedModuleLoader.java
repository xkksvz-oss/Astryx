package com.afterdarkz.astrx.runtime;

import android.content.Context;
import android.util.Log;

import org.levimc.launcher.core.mods.Mod;
import org.levimc.launcher.core.mods.ModManager;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Loads the allowlisted BedrockTools HUD/visual module pack in Minecraft's own process. */
final class EmbeddedModuleLoader {
    private static final String TAG = "ASTRYX";
    private static final String ASSET = "astryx/ASTRYX.levipack";
    private static boolean attempted;
    private static boolean loaded;

    private EmbeddedModuleLoader() {}

    static synchronized boolean initialize(Context context) {
        if (loaded) return true;
        if (attempted) return false;
        attempted = true;
        File root = new File(context.getFilesDir(), "astryx/mods/ASTRYX");
        try {
            // Preloader must be loaded first: BedrockTools links against its exported API.
            System.loadLibrary("preloader");
            extractPack(context, root);
            File manifest = new File(root, "manifest.json");
            File library = new File(root, "libBedrockTools.so");
            if (!manifest.isFile() || !library.isFile() || library.length() < 4096L) {
                throw new IllegalStateException("Native module pack is incomplete");
            }
            boolean registered = ModManager.nativeLoadMod(
                    library.getAbsolutePath(), root.getAbsolutePath(), (Mod) null);
            if (!registered) throw new IllegalStateException("Preloader rejected BedrockTools module");
            ModManager.nativeEnableLoadedMods();
            loaded = true;
            Log.i(TAG, "BedrockTools HUD/visual modules registered in Minecraft process");
            return true;
        } catch (Throwable error) {
            Log.e(TAG, "Native module runtime failed to initialize", error);
            return false;
        }
    }

    private static void extractPack(Context context, File root) throws Exception {
        if (!root.exists() && !root.mkdirs()) {
            throw new IllegalStateException("Cannot create native module directory");
        }
        try (InputStream raw = context.getAssets().open(ASSET);
             ZipInputStream zip = new ZipInputStream(raw)) {
            ZipEntry entry;
            byte[] buffer = new byte[16 * 1024];
            while ((entry = zip.getNextEntry()) != null) {
                String name = entry.getName().replace('\\\\', '/');
                if (name.isEmpty() || name.startsWith("/") || name.contains("../")
                        || name.equals("..")) {
                    throw new IllegalStateException("Unsafe module archive path: " + name);
                }
                File output = new File(root, name);
                String rootPath = root.getCanonicalPath() + File.separator;
                if (!output.getCanonicalPath().startsWith(rootPath)) {
                    throw new IllegalStateException("Module archive path escapes its directory");
                }
                if (entry.isDirectory()) {
                    if (!output.isDirectory() && !output.mkdirs()) {
                        throw new IllegalStateException("Cannot create " + name);
                    }
                } else {
                    File parent = output.getParentFile();
                    if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
                        throw new IllegalStateException("Cannot create module subdirectory");
                    }
                    try (FileOutputStream file = new FileOutputStream(output)) {
                        int count;
                        while ((count = zip.read(buffer)) != -1) file.write(buffer, 0, count);
                    }
                }
                zip.closeEntry();
            }
        }
    }
}
