#!/usr/bin/env python3
"""Add ASTRYX's in-process Java-to-Preloader module-loader JNI bridge."""
from __future__ import annotations

import sys
from pathlib import Path

SOURCE = r'''#include <jni.h>

#include <filesystem>
#include <optional>
#include <string>

#include "pl/internal/ModManager.h"

namespace {

bool readString(JNIEnv *env, jstring value, std::string &out) {
    if (!value) return false;
    const char *chars = env->GetStringUTFChars(value, nullptr);
    if (!chars) return false;
    out.assign(chars);
    env->ReleaseStringUTFChars(value, chars);
    return true;
}

jboolean loadMod(JNIEnv *env, jstring libraryPath, jstring modRootPath,
                 bool hasModRoot) {
    std::string library;
    if (!readString(env, libraryPath, library) || library.empty()) {
        return JNI_FALSE;
    }

    std::optional<std::filesystem::path> sourceDirectory;
    if (hasModRoot) {
        std::string root;
        if (!readString(env, modRootPath, root) || root.empty()) {
            return JNI_FALSE;
        }
        sourceDirectory = std::filesystem::path(root);
    }

    JavaVM *vm = nullptr;
    if (env->GetJavaVM(&vm) != JNI_OK || !vm) {
        return JNI_FALSE;
    }

    try {
        return ModManager::LoadModLibrary(
                std::filesystem::path(library), sourceDirectory, vm)
                ? JNI_TRUE : JNI_FALSE;
    } catch (...) {
        return JNI_FALSE;
    }
}

} // namespace

extern "C" {

JNIEXPORT jboolean JNICALL
Java_org_levimc_launcher_core_mods_ModManager_nativeLoadMod__Ljava_lang_String_2Lorg_levimc_launcher_core_mods_Mod_2(
        JNIEnv *env, jclass, jstring libraryPath, jobject) {
    return loadMod(env, libraryPath, nullptr, false);
}

JNIEXPORT jboolean JNICALL
Java_org_levimc_launcher_core_mods_ModManager_nativeLoadMod__Ljava_lang_String_2Ljava_lang_String_2Lorg_levimc_launcher_core_mods_Mod_2(
        JNIEnv *env, jclass, jstring libraryPath, jstring modRootPath, jobject) {
    return loadMod(env, libraryPath, modRootPath, true);
}

JNIEXPORT void JNICALL
Java_org_levimc_launcher_core_mods_ModManager_nativeEnableLoadedMods(
        JNIEnv *, jclass) {
    ModManager::EnableLoadedMods();
}

JNIEXPORT void JNICALL
Java_org_levimc_launcher_core_mods_ModManager_nativeDisableAndUnloadLoadedMods(
        JNIEnv *, jclass) {
    ModManager::DisableAndUnloadLoadedMods();
}

} // extern "C"
'''


def main() -> int:
    if len(sys.argv) != 2:
        print("usage: prepare_preloader.py <Preloader checkout>", file=sys.stderr)
        return 2

    root = Path(sys.argv[1]).resolve()
    cmake = root / "CMakeLists.txt"
    header = root / "src/pl/internal/ModManager.h"
    if not cmake.is_file() or not header.is_file():
        raise FileNotFoundError("Pinned Preloader CMake/API files are missing")

    source_path = root / "src/pl/runtime/ModManagerJni.cpp"
    if source_path.exists() and source_path.read_text(encoding="utf-8") != SOURCE:
        raise RuntimeError("Refusing to overwrite a different ModManagerJni.cpp")
    source_path.write_text(SOURCE, encoding="utf-8")

    content = cmake.read_text(encoding="utf-8")
    anchor = "        src/pl/runtime/ExternalModBridgeJni.cpp\n"
    addition = anchor + "        src/pl/runtime/ModManagerJni.cpp\n"
    if addition not in content:
        if content.count(anchor) != 1:
            raise RuntimeError("Cannot locate Preloader JNI source list anchor")
        content = content.replace(anchor, addition, 1)
        cmake.write_text(content, encoding="utf-8")

    patched = cmake.read_text(encoding="utf-8")
    if patched.count("src/pl/runtime/ModManagerJni.cpp") != 1:
        raise RuntimeError("Preloader JNI loader source was not added exactly once")
    if "PRELOADER_SOURCES" not in patched:
        raise RuntimeError("Preloader CMake source list is missing")

    print("Added ASTRYX JNI exports for nativeLoadMod, enable and unload.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
