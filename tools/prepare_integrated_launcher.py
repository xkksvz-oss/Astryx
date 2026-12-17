#!/usr/bin/env python3
"""Patch the pinned LeviLauncher Android host into an ASTRYX-branded runtime."""
from __future__ import annotations
import json
import shutil
import subprocess
import sys
import zipfile
from pathlib import Path

APP = "app/src/main"
GRADLE = "app/build.gradle"
STRINGS = f"{APP}/res/values/strings.xml"
MAIN_ACTIVITY = f"{APP}/java/org/levimc/launcher/ui/activities/MainActivity.java"
DISCORD = f"{APP}/java/org/levimc/launcher/core/discord/DiscordPresence.java"
RUNTIME = f"{APP}/java/org/levimc/launcher/core/minecraft/MinecraftRuntimePreparer.kt"

DISCORD_STUB = """package org.levimc.launcher.core.discord;
import android.app.Application;
/** Discord rich presence is intentionally disabled in the ASTRYX build. */
public final class DiscordPresence {
    private DiscordPresence() {}
    public static void initialize(Application application) {}
    public static boolean isConfigured() { return false; }
    public static void refresh() {}
    public static void shutdown() {}
}
"""

INSTALLER = r'''
    /**
     * Installs ASTRYX's bundled native HUD as a normal Preloader mod for this
     * Minecraft instance before ModNativeLoader scans the mods directory.
     */
    private fun installBundledAstryxMod(
        context: Context,
        version: GameVersion,
        modManager: ModManager,
        listener: ProgressListener,
        trace: LaunchTrace
    ) {
        val modsRoot = version.modsDir
        if (modsRoot == null) {
            listener.onLog("ASTRYX native modules skipped: this instance has no mods directory")
            return
        }

        val markerName = ".astryx-managed"
        val packageVersionFallback = "0.1.0"
        val requiredFiles = setOf(
            "manifest.json",
            "libBedrockTools.so",
            "icon.png",
            "resources/minecraft.ttf",
            "THIRD_PARTY_NOTICES.txt"
        )
        var staging: File? = null

        try {
            if (!modsRoot.exists() && !modsRoot.mkdirs()) {
                throw java.io.IOException("Cannot create ${modsRoot.absolutePath}")
            }

            // Do not overwrite a user-installed mod folder with the same name.
            var targetName = "ASTRYX_NATIVE"
            var target = File(modsRoot, targetName)
            var suffix = 2
            while (target.exists() && !File(target, markerName).isFile) {
                targetName = "ASTRYX_NATIVE_$suffix"
                target = File(modsRoot, targetName)
                suffix++
            }

            if (target.isDirectory && File(target, markerName).isFile &&
                File(target, "libBedrockTools.so").isFile) {
                val installedVersion = runCatching {
                    org.json.JSONObject(File(target, "manifest.json").readText()).optString(
                        "version", packageVersionFallback
                    )
                }.getOrDefault(packageVersionFallback)
                if (File(target, markerName).readText().trim() == installedVersion) {
                    modManager.refreshMods()
                    val existing = modManager.getMods().firstOrNull { it.id == targetName }
                    if (existing != null && !existing.isEnabled) {
                        modManager.setModEnabled(targetName, true)
                    }
                    trace.mark("ASTRYX native package already installed", installedVersion)
                    return
                }
            }

            val stageDir = File(modsRoot, ".$targetName.staging")
            staging = stageDir
            if (stageDir.exists() && !stageDir.deleteRecursively()) {
                throw java.io.IOException("Cannot clear ${stageDir.absolutePath}")
            }
            if (!stageDir.mkdirs()) {
                throw java.io.IOException("Cannot create ${stageDir.absolutePath}")
            }

            val extracted = linkedSetOf<String>()
            var totalBytes = 0L
            java.util.zip.ZipInputStream(context.assets.open("astryx/ASTRYX.levipack")).use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val entry = input.nextEntry ?: break
                    val name = entry.name.replace('\\', '/')
                    if (entry.isDirectory) {
                        input.closeEntry()
                        continue
                    }
                    if (name.startsWith("/") || name.split('/').any { it == ".." || it == "." }) {
                        throw SecurityException("Unsafe ASTRYX package path: $name")
                    }
                    if (!requiredFiles.contains(name)) {
                        throw SecurityException("Unexpected ASTRYX package entry: $name")
                    }
                    if (!extracted.add(name)) {
                        throw SecurityException("Duplicate ASTRYX package entry: $name")
                    }

                    val output = File(stageDir, name)
                    val stagingPrefix = stageDir.canonicalPath + File.separator
                    if (!output.canonicalPath.startsWith(stagingPrefix)) {
                        throw SecurityException("ASTRYX package path escaped its staging directory")
                    }
                    val parent = output.parentFile
                    if (parent != null && !parent.exists() && !parent.mkdirs()) {
                        throw java.io.IOException("Cannot create ${parent.absolutePath}")
                    }
                    java.io.FileOutputStream(output).use { stream ->
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            totalBytes += count
                            if (totalBytes > 32L * 1024L * 1024L) {
                                throw java.io.IOException("ASTRYX package exceeds the extraction size limit")
                            }
                            stream.write(buffer, 0, count)
                        }
                    }
                    input.closeEntry()
                }
            }

            if (!extracted.containsAll(requiredFiles)) {
                val missing = requiredFiles - extracted
                throw java.io.IOException("ASTRYX package is incomplete: ${missing.joinToString()}")
            }

            val manifestFile = File(stageDir, "manifest.json")
            val manifest = org.json.JSONObject(manifestFile.readText())
            if (manifest.optString("type") != "preload-native" ||
                manifest.optString("entry") != "libBedrockTools.so") {
                throw java.io.IOException("ASTRYX native package manifest is not supported")
            }
            val supportedVersions = manifest.optJSONArray("minecraft_versions")
            val supportsThisVersion = supportedVersions?.let { versions ->
                (0 until versions.length()).any { versions.optString(it) == version.versionCode }
            } ?: false
            if (!supportsThisVersion) {
                throw java.io.IOException("ASTRYX native modules are built for Minecraft 1.26.60.4; current version is ${version.versionCode}")
            }
            val packageVersion = manifest.optString("version", packageVersionFallback)
            if (!File(stageDir, "libBedrockTools.so").isFile ||
                File(stageDir, "libBedrockTools.so").length() < 4096L) {
                throw java.io.IOException("ASTRYX native library is missing or invalid")
            }
            File(stageDir, markerName).writeText(packageVersion)

            if (target.exists() && !target.deleteRecursively()) {
                throw java.io.IOException("Cannot replace the previous ASTRYX package")
            }
            if (!stageDir.renameTo(target)) {
                throw java.io.IOException("Cannot atomically install the ASTRYX package")
            }
            staging = null

            modManager.refreshMods()
            val installed = modManager.getMods().firstOrNull { it.id == targetName }
                ?: throw java.io.IOException("ASTRYX package was installed but not discovered by ModManager")
            if (!installed.isEnabled) {
                modManager.setModEnabled(targetName, true)
            }

            listener.onLog("ASTRYX native HUD package installed: $packageVersion")
            trace.mark("ASTRYX native package installed", "$targetName / $packageVersion")
        } catch (error: Throwable) {
            staging?.deleteRecursively()
            val detail = error.message ?: error.javaClass.simpleName
            listener.onLog("ASTRYX native modules unavailable: $detail")
            trace.warning("ASTRYX native package installation failed", detail)
        }
    }
'''

def replace_once(content: str, old: str, new: str, label: str) -> str:
    count = content.count(old)
    if count != 1:
        raise RuntimeError(f"{label}: expected one anchor, found {count}")
    return content.replace(old, new, 1)

def patch_file(root: Path, rel: str, transform, label: str) -> None:
    path = root / rel
    if not path.is_file():
        raise FileNotFoundError(f"Required upstream file is missing: {path}")
    before = path.read_text(encoding="utf-8")
    after = transform(before)
    if before == after:
        raise RuntimeError(f"{label}: patch made no change")
    path.write_text(after, encoding="utf-8")

def patch_gradle(content: str) -> str:
    content = replace_once(content, 'applicationId "org.levimc.launcher"',
                           'applicationId "com.afterdarkz.astryx"', "applicationId")
    content = replace_once(content, "    implementation files('libs/discord_partner_sdk.aar')\n",
                           "", "private Discord SDK dependency")
    return replace_once(content, "versionName getGitTag()", 'versionName "0.1.0"', "versionName")

def patch_strings(content: str) -> str:
    content = replace_once(content, '<string name="app_name">LeviLauncher</string>',
                           '<string name="app_name">ASTRYX</string>', "app name")
    content = replace_once(content, '<string name="copyright">©2024–2026 LeviMC. All rights reserved.</string>',
                           '<string name="copyright">ASTRYX by Afterdarkz1 • Runtime powered by LeviMC.</string>',
                           "about copyright")
    return replace_once(
        content,
        '<string name="about_footer_github">GitHub: https://github.com/LiteLDev/LeviLauncher-Android</string>',
        '<string name="about_footer_github">GitHub: https://github.com/xkksvz-oss/Astryx</string>',
        "about repository"
    )

def patch_main_activity(content: str) -> str:
    block = (
        '        if (!isInstanceShortcutIntent()) {\n'
        '            new GithubReleaseUpdater(this, "LiteLDev", "LeviLauncher-Android", permissionResultLauncher).checkUpdateOnLaunch();\n'
        '        }\n'
    )
    return replace_once(content, block, "", "upstream self-update block")

def patch_runtime(content: str) -> str:
    anchor = (
        "        modManager.setCurrentVersion(version)\n"
        "        orderPackageMods(context, version, modManager, listener, trace)"
    )
    replacement = (
        "        modManager.setCurrentVersion(version)\n"
        "        installBundledAstryxMod(context, version, modManager, listener, trace)\n"
        "        orderPackageMods(context, version, modManager, listener, trace)"
    )
    content = replace_once(content, anchor, replacement, "native mod load ordering")
    method_anchor = "    private fun orderPackageMods("
    if content.count(method_anchor) != 1:
        raise RuntimeError("runtime installer insertion point is not unique")
    return content.replace(method_anchor, INSTALLER + "\n" + method_anchor, 1)


def pin_native_package(root: Path) -> None:
    package = root / APP / "assets" / "astryx" / "ASTRYX.levipack"
    if not package.is_file():
        raise FileNotFoundError(f"Bundled native package is missing: {package}")
    temp = package.with_suffix(package.suffix + ".tmp")
    with zipfile.ZipFile(package, "r") as source:
        entries = [(info, source.read(info.filename)) for info in source.infolist()]
    manifests = [data for info, data in entries if info.filename == "manifest.json"]
    if len(manifests) != 1:
        raise RuntimeError("Native package must contain exactly one manifest.json")
    manifest = json.loads(manifests[0].decode("utf-8"))
    if manifest.get("type") != "preload-native" or manifest.get("entry") != "libBedrockTools.so":
        raise RuntimeError("Unexpected native package manifest")
    manifest["minecraft_versions"] = ["1.26.60.4"]
    manifest_bytes = (json.dumps(manifest, indent=2, ensure_ascii=False) + "\n").encode("utf-8")
    with zipfile.ZipFile(temp, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=9) as output:
        for info, data in entries:
            output.writestr(info, manifest_bytes if info.filename == "manifest.json" else data)
    with zipfile.ZipFile(temp, "r") as check:
        verified = json.loads(check.read("manifest.json").decode("utf-8"))
        if verified.get("minecraft_versions") != ["1.26.60.4"]:
            raise RuntimeError("Failed to pin the native package to Minecraft 1.26.60.4")
        if check.testzip() is not None:
            raise RuntimeError("Native package ZIP verification failed")
    temp.replace(package)

def main() -> int:
    if len(sys.argv) != 2:
        print("usage: prepare_integrated_launcher.py <LeviLauncher checkout>", file=sys.stderr)
        return 2
    root = Path(sys.argv[1]).resolve()
    pin_native_package(root)
    patch_file(root, GRADLE, patch_gradle, "Gradle branding and optional SDK")
    patch_file(root, STRINGS, patch_strings, "launcher strings")
    patch_file(root, MAIN_ACTIVITY, patch_main_activity, "disable upstream updater")
    patch_file(root, RUNTIME, patch_runtime, "install ASTRYX package before native scan")
    subprocess.run([sys.executable, str(Path(__file__).with_name("prepare_astryx_click_gui.py")), str(root)], check=True)
    (root / DISCORD).write_text(DISCORD_STUB, encoding="utf-8")

    licenses = root / APP / "assets" / "licenses"
    licenses.mkdir(parents=True, exist_ok=True)
    upstream_license = root / "LICENSE"
    if not upstream_license.is_file():
        raise FileNotFoundError("LeviLauncher LICENSE is missing")
    shutil.copy2(upstream_license, licenses / "LICENSE-LeviLauncher-Apache-2.0.txt")
    (licenses / "ASTRYX-THIRD-PARTY-NOTICES.txt").write_text(
        "ASTRYX Android runtime\n"
        "ASTRYX client integration by Afterdarkz1.\n"
        "Minecraft host/runtime derived from LeviLauncher-Android by LiteLDev / LeviMC.\n"
        "Source: https://github.com/LiteLDev/LeviLauncher-Android\n"
        "License: Apache License 2.0 (see LICENSE-LeviLauncher-Apache-2.0.txt).\n\n"
        "Native HUD modules derive from BedrockTools by RadiantByte.\n"
        "Source: https://github.com/QYCottage/BedrockTools\n"
        "License: MIT; the package includes THIRD_PARTY_NOTICES.txt.\n",
        encoding="utf-8"
    )
    print("Integrated ASTRYX native modules and the in-game ClickGUI into the LeviLauncher Minecraft activity.")
    return 0

if __name__ == "__main__":
    raise SystemExit(main())
