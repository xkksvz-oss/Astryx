#!/usr/bin/env python3
"""Fail the ASTRYX build if the Apollon-inspired in-game bridge is incomplete.

This verifies the rebuilt ASTRYX integration, not the original Apollon binary.
It deliberately checks public host/Preloader interfaces and never copies or
loads Apollon's proprietary libReverseSigma.so.
"""
from __future__ import annotations

import json
import struct
import sys
import zipfile
from pathlib import Path


def require_file(root: Path, relative: str) -> Path:
    path = root / relative
    if not path.is_file():
        raise RuntimeError(f"Required integration file is missing: {path}")
    return path


def require_tokens(path: Path, tokens: tuple[str, ...], label: str) -> str:
    content = path.read_text(encoding="utf-8")
    missing = [token for token in tokens if token not in content]
    if missing:
        raise RuntimeError(f"{label}: missing {', '.join(missing)} in {path}")
    return content


def verify_levipack(launcher: Path) -> None:
    package = require_file(launcher, "app/src/main/assets/astryx/ASTRYX.levipack")
    with zipfile.ZipFile(package) as archive:
        bad_entry = archive.testzip()
        if bad_entry:
            raise RuntimeError(f"ASTRYX LeviPack ZIP is damaged at {bad_entry}")
        manifest = json.loads(archive.read("manifest.json").decode("utf-8"))
        if manifest.get("type") != "preload-native":
            raise RuntimeError("ASTRYX package is not a Preloader native module")
        if manifest.get("entry") != "libBedrockTools.so":
            raise RuntimeError("Unexpected native entry point")
        if manifest.get("minecraft_versions") != ["1.26.60.4"]:
            raise RuntimeError("Native package must be pinned to Minecraft 1.26.60.4")
        if "THIRD_PARTY_NOTICES.txt" not in archive.namelist():
            raise RuntimeError("Native package is missing third-party notices")
        binary = archive.read("libBedrockTools.so")
        if len(binary) < 4096 or binary[:4] != b"\x7fELF":
            raise RuntimeError("libBedrockTools.so is missing or not an ELF library")
        if binary[5] != 1:
            raise RuntimeError("Expected little-endian ARM64 ELF")
        machine = struct.unpack_from("<H", binary, 18)[0]
        if machine != 183:
            raise RuntimeError(f"Expected AArch64 ELF machine 183, got {machine}")


def verify_launcher(launcher: Path) -> None:
    base = "app/src/main/java/org/levimc/launcher"
    gui = require_file(
        launcher,
        f"{base}/core/mods/inbuilt/overlay/AstryxClickGui.java",
    )
    require_tokens(
        gui,
        (
            "TYPE_APPLICATION_PANEL",
            "getWindowToken()",
            "windowManager.addView",
            "ExternalModBridge.getExternalModsInfo",
            "ExternalModBridge.toggleExternalMod",
            "ExternalModBridge.setExternalModConfig",
            "setHotbarSlotEnabled",
            "isHotbarSlotEnabled",
            "refreshHotbarSlots",
        ),
        "In-game ClickGUI",
    )

    manager = require_file(
        launcher,
        f"{base}/core/mods/inbuilt/overlay/InbuiltOverlayManager.java",
    )
    require_tokens(
        manager,
        (
            "getOrCreateAstryxClickGui",
            "getOrCreateAstryxClickGui().show()",
            "astryxClickGui.hide()",
            "setActivityActive",
            "hideAllOverlays",
        ),
        "Overlay manager lifecycle",
    )

    activity = require_file(
        launcher,
        f"{base}/core/minecraft/MinecraftActivity.kt",
    )
    require_tokens(
        activity,
        (
            "overlayManager?.showEnabledOverlays()",
            "overlayManager?.handleTouchEvent(event)",
            "overlayManager?.setActivityActive(false)",
            "overlayManager?.tick()",
            "stopInbuiltModServices()",
        ),
        "Minecraft activity input/lifecycle",
    )

    bridge = require_file(
        launcher,
        f"{base}/core/mods/inbuilt/ExternalModBridge.java",
    )
    require_tokens(
        bridge,
        (
            "nativeGetExternalModsInfo",
            "nativeToggleExternalMod",
            "nativeSetExternalModConfig",
            "nativeGetExternalModConfigSchema",
        ),
        "Preloader JNI bridge",
    )

    hotbar = require_file(
        launcher,
        f"{base}/core/mods/inbuilt/nativemod/HotbarSlotMod.java",
    )
    require_tokens(
        hotbar,
        (
            "nativeSetSlotState",
            "nativeHasItem",
            "nativeGetItemCount",
            "nativeSetEnabled",
        ),
        "Hotbar Slot native integration",
    )


def verify_native_source(native: Path) -> None:
    runtime = require_file(native, "src/core/Runtime.cpp")
    require_tokens(
        runtime,
        (
            'std::strcmp(command, "com.afterdarkz.astryx") == 0',
            'std::strcmp(command, "com.afterdarkz.astryx:minecraft") == 0',
        ),
        "ASTRYX native process identity",
    )

    game_hooks = require_file(native, "src/core/GameHooks.cpp")
    require_tokens(
        game_hooks,
        (
            "const bool eglHookInstalled = hookEgl();",
            "&& eglHookInstalled;",
            "FrameEvent event;",
            "bus().publish(event);",
        ),
        "Bedrock EGL frame callback",
    )

    registry = require_file(native, "src/modules/ModuleRegistry.cpp")
    require_tokens(
        registry,
        (
            "registry.emplace<ArmorHudModule>();",
            "registry.emplace<PingCounterModule>();",
            "registry.emplace<TablistModule>();",
            "registry.emplace<FpsCounterModule>();",
        ),
        "Required ASTRYX native modules",
    )

    ping_header = require_file(native, "src/modules/hud/pingcounter.hpp")
    require_tokens(
        ping_header,
        ("std::atomic_int m_ping", "std::atomic_bool m_pingValid", "void* m_hook = nullptr;"),
        "Ping Counter thread-safe state",
    )
    ping_source = require_file(native, "src/modules/hud/pingcounter.cpp")
    require_tokens(
        ping_source,
        (
            "m_pingValid.store(true, std::memory_order_release)",
            "m_patched = hook != nullptr;",
            "bedrocktools::hooks::remove(static_cast<bedrocktools::hooks::Handle>(m_hook))",
            "submitDrawCommands(moduleId, {});",
            '"Ping: --"',
        ),
        "Ping Counter live value and cleanup",
    )

    armor = require_file(native, "src/modules/hud/armorhud.cpp")
    require_tokens(
        armor,
        (
            "ArmorHudModule::ArmorHudModule()",
            "bedrocktools::memory::resolve",
            "hudRendererHook",
        ),
        "Armor HUD Bedrock render integration",
    )


def main() -> int:
    if len(sys.argv) != 3:
        print(
            "usage: verify_apollon_integration.py <LeviLauncher checkout> <BedrockTools checkout>",
            file=sys.stderr,
        )
        return 2
    launcher = Path(sys.argv[1]).resolve()
    native = Path(sys.argv[2]).resolve()
    verify_levipack(launcher)
    verify_launcher(launcher)
    verify_native_source(native)
    print("PASS: ASTRYX in-game window, touch/lifecycle, JNI module bridge,")
    print("      Armor HUD, Ping Counter, Tablist, FPS and Hotbar Slot are wired.")
    print("      Target: Minecraft Bedrock 1.26.60.4 / Android arm64-v8a.")
    print("NOTE: This is a static integration/build check, not a device gameplay test.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
