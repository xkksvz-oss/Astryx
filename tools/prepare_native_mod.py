#!/usr/bin/env python3
"""Prepare the pinned BedrockTools source as ASTRYX's native HUD module set."""
from __future__ import annotations

import re
import sys
from pathlib import Path

ALLOWED_MODULES = {
    "FullbrightModule", "MotionBlurModule", "FogColorModule", "GlintColorModule",
    "TntTimerModule", "NoFogModule", "PingCounterModule", "FpsCounterModule",
    "BreakIndicatorModule", "PlayerCoordsModule", "CompassModule", "ArmorHudModule",
    "PotionHudModule", "WorldTimeModule", "TotemCounterModule", "ArrowCounterModule",
    "PotCounterModule", "SpeedDisplayModule", "DebugMenuModule", "ViewModelModule",
    "MapPreviewModule", "ChatHeadsModule", "ColoredLightsModule", "SwingModifierModule",
    "KeystrokesModule", "ThirdPersonNametagModule", "TablistModule", "ChunkBorderModule",
    "ZoomModule", "CinematicCameraModule", "BreadcrumbsModule", "FreelookModule",
    "LightOverlayModule", "ShulkerPreviewModule", "ConnectedGlassModule",
}
REQUIRED_MODULES = {
    "ArmorHudModule", "KeystrokesModule", "PingCounterModule",
    "TablistModule", "ZoomModule", "FpsCounterModule", "FreelookModule",
}
METADATA = {
    "Name": "ASTRYX",
    "Author": "Afterdarkz1 (based on BedrockTools by RadiantByte)",
    "Description": "ASTRYX native HUD and visual modules for Minecraft Bedrock on Android.",
    "Version": "0.1.0",
}

FPS_HEADER = r'''#pragma once

#include "../Module.hpp"
#include <chrono>

class FpsCounterModule : public Module {
public:
    FpsCounterModule();

    void onEnable() override;
    void onDisable() override;
    void onFrame() override;
    void loadConfig(const nlohmann::json& j) override;
    void saveConfig(nlohmann::json& j) override;

private:
    float hudPosX = 18.0f;
    float hudPosY = 36.0f;
    bool isHudModule = true;
    float m_size = 18.0f;
    bool m_background = true;
    float m_backgroundOpacity = 0.35f;
    std::chrono::steady_clock::time_point m_sampleStart{};
    unsigned int m_frameCount = 0;
    int m_displayedFps = 0;
};
'''

FPS_SOURCE = r'''#include "fpscounter.hpp"
#include "modules/ModuleRegistry.hpp"

#include <algorithm>
#include <array>
#include <chrono>
#include <cmath>
#include <string>
#include <vector>

FpsCounterModule::FpsCounterModule()
    : Module("FPS", "Displays the current client frame rate.") {}

void FpsCounterModule::onEnable() {
    m_sampleStart = std::chrono::steady_clock::now();
    m_frameCount = 0;
    m_displayedFps = 0;
}

void FpsCounterModule::onDisable() {
    const std::vector<PLModMenu_DrawCommand> commands;
    submitDrawCommands(moduleId, commands);
}

void FpsCounterModule::onFrame() {
    if (!enabled) return;

    using Clock = std::chrono::steady_clock;
    const auto now = Clock::now();
    if (m_sampleStart.time_since_epoch().count() == 0) {
        m_sampleStart = now;
    }

    ++m_frameCount;
    const auto elapsed = now - m_sampleStart;
    if (elapsed >= std::chrono::milliseconds(500)) {
        const double seconds = std::chrono::duration<double>(elapsed).count();
        if (seconds > 0.0) {
            m_displayedFps = static_cast<int>(
                std::lround(static_cast<double>(m_frameCount) / seconds));
        }
        m_frameCount = 0;
        m_sampleStart = now;
    }

    const std::string label = "FPS: " + std::to_string(m_displayedFps);
    const float textWidth = static_cast<float>(label.size()) * m_size * 0.58f;
    const float width = textWidth + 12.0f;
    const float height = m_size + 8.0f;

    std::vector<PLModMenu_DrawCommand> commands;
    if (m_background) {
        PLModMenu_DrawCommand background{};
        background.type = PL_DRAW_RECT_FILLED;
        background.x = hudPosX;
        background.y = hudPosY;
        background.w = width;
        background.h = height;
        const float opacity = std::clamp(m_backgroundOpacity, 0.0f, 1.0f);
        background.color = static_cast<std::uint32_t>(opacity * 255.0f) << 24;
        commands.push_back(background);
    }

    PLModMenu_DrawCommand text{};
    text.type = PL_DRAW_TEXT;
    text.x = hudPosX + 6.0f;
    text.y = hudPosY;
    text.w = textWidth;
    text.h = height;
    text.color = 0xFFFFFFFFu;
    text.size = m_size;
    text.text = label.c_str();
    commands.push_back(text);
    submitDrawCommands(moduleId, commands);
}

void FpsCounterModule::loadConfig(const nlohmann::json& j) {
    Module::loadConfig(j);
    if (j.contains("hudPosX")) hudPosX = j["hudPosX"].get<float>();
    if (j.contains("hudPosY")) hudPosY = j["hudPosY"].get<float>();
    if (j.contains("isHudModule")) isHudModule = j["isHudModule"].get<bool>();
    if (j.contains("m_size")) m_size = j["m_size"].get<float>();
    if (j.contains("m_background")) m_background = j["m_background"].get<bool>();
    if (j.contains("m_backgroundOpacity")) {
        m_backgroundOpacity = j["m_backgroundOpacity"].get<float>();
    }
    m_sampleStart = {};
    m_frameCount = 0;
}

void FpsCounterModule::saveConfig(nlohmann::json& j) {
    Module::saveConfig(j);
    j["hudPosX"] = hudPosX;
    j["hudPosY"] = hudPosY;
    j["isHudModule"] = isHudModule;
    j["m_size"] = m_size;
    j["m_background"] = m_background;
    j["m_backgroundOpacity"] = m_backgroundOpacity;
}
'''


def replace_metadata(header: Path) -> None:
    content = header.read_text(encoding="utf-8")
    for key, value in METADATA.items():
        pattern = re.compile(
            rf'(^\s*inline\s+constexpr\s+std::string_view\s+{key}\s*=\s*")[^"]*(";\s*$)',
            re.MULTILINE,
        )
        content, count = pattern.subn(
            lambda match: match.group(1) + value + match.group(2), content
        )
        if count != 1:
            raise RuntimeError(
                f"Expected exactly one {key} metadata declaration; found {count}"
            )
    header.write_text(content, encoding="utf-8")


def add_fps_counter(root: Path, registry: Path) -> None:
    hud_dir = root / "src/modules/hud"
    hud_dir.mkdir(parents=True, exist_ok=True)
    (hud_dir / "fpscounter.hpp").write_text(FPS_HEADER, encoding="utf-8")
    (hud_dir / "fpscounter.cpp").write_text(FPS_SOURCE, encoding="utf-8")

    content = registry.read_text(encoding="utf-8")
    include_line = '#include "hud/fpscounter.hpp"'
    if include_line not in content:
        anchor = '#include "hud/pingcounter.hpp"'
        if anchor not in content:
            raise RuntimeError("Cannot locate Ping Counter include for FPS module insertion")
        content = content.replace(anchor, anchor + "\n" + include_line, 1)

    registration_line = "registry.emplace<PingCounterModule>();"
    fps_registration = "registry.emplace<FpsCounterModule>();"
    if fps_registration not in content:
        if registration_line not in content:
            raise RuntimeError("Cannot locate Ping Counter registration for FPS module insertion")
        content = content.replace(
            registration_line, registration_line + "\n    " + fps_registration, 1
        )
    registry.write_text(content, encoding="utf-8")



def make_ping_counter_truthful(root: Path) -> None:
    header = root / "src/modules/hud/pingcounter.hpp"
    source = root / "src/modules/hud/pingcounter.cpp"
    if not header.is_file() or not source.is_file():
        raise FileNotFoundError("Pinned BedrockTools Ping Counter source is missing")

    h = header.read_text(encoding="utf-8")
    s = source.read_text(encoding="utf-8")

    def replace_one(content: str, old: str, new: str, label: str) -> str:
        count = content.count(old)
        if count != 1:
            raise RuntimeError(f"{label}: expected one anchor, found {count}")
        return content.replace(old, new, 1)

    h = replace_one(
        h,
        '#pragma once\n\n#include "../Module.hpp"\n',
        '#pragma once\n\n#include "../Module.hpp"\n#include <atomic>\n',
        "Ping Counter atomic include",
    )
    h = replace_one(
        h,
        "    int m_ping = 0;\n",
        "    std::atomic_int m_ping{0};\n    std::atomic_bool m_pingValid{false};\n",
        "Ping Counter measurement state",
    )
    h = replace_one(
        h,
        "    void* m_patchTarget = nullptr;\n",
        "    void* m_patchTarget = nullptr;\n    void* m_hook = nullptr;\n",
        "Ping Counter hook handle",
    )
    s = replace_one(
        s,
        "            g_pingMod->m_ping = avgPing;\n",
        "            g_pingMod->m_ping.store(avgPing, std::memory_order_relaxed);\n"
        "            g_pingMod->m_pingValid.store(true, std::memory_order_release);\n",
        "Ping Counter measured value update",
    )
    s = replace_one(
        s,
        "PingCounterModule::~PingCounterModule() {\n    if (g_pingMod == this) g_pingMod = nullptr;\n}\n",
        "PingCounterModule::~PingCounterModule() {\n    onDisable();\n    if (g_pingMod == this) g_pingMod = nullptr;\n}\n",
        "Ping Counter destructor cleanup",
    )
    s = replace_one(
        s,
        "void PingCounterModule::applyPatch() {\n"
        "    if (m_patched || !m_patchTarget) return;\n"
        "    bedrocktools::hooks::install(m_patchTarget, (void*)_update_hook, (void**)&_update_orig);\n"
        "    m_patched = true;\n"
        "}\n",
        "void PingCounterModule::applyPatch() {\n"
        "    if (m_patched || !m_patchTarget) return;\n"
        "    auto hook = bedrocktools::hooks::install(m_patchTarget, (void*)_update_hook, (void**)&_update_orig);\n"
        "    m_hook = hook;\n"
        "    m_patched = hook != nullptr;\n"
        "}\n",
        "Ping Counter verify successful hook installation",
    )
    s = replace_one(
        s,
        "void PingCounterModule::onEnable() {\n    applyPatch();\n}\n",
        "void PingCounterModule::onEnable() {\n"
        "    m_pingValid.store(false, std::memory_order_release);\n"
        "    applyPatch();\n"
        "}\n",
        "Ping Counter enable reset",
    )
    s = replace_one(
        s,
        "void PingCounterModule::onDisable() {\n}\n",
        "void PingCounterModule::onDisable() {\n"
        "    m_pingValid.store(false, std::memory_order_release);\n"
        "    if (m_hook) {\n"
        "        bedrocktools::hooks::remove(static_cast<bedrocktools::hooks::Handle>(m_hook));\n"
        "        m_hook = nullptr;\n"
        "        _update_orig = nullptr;\n"
        "        m_patched = false;\n"
        "    }\n"
        "    submitDrawCommands(moduleId, {});\n"
        "}\n",
        "Ping Counter disable reset",
    )
    s = replace_one(
        s,
        '    std::string text = "Ping: " + std::to_string(m_ping) + " ms";\n',
        '    const bool valid = m_pingValid.load(std::memory_order_acquire);\n'
        '    const int ping = m_ping.load(std::memory_order_relaxed);\n'
        '    const std::string text = valid ? ("Ping: " + std::to_string(ping) + " ms") : "Ping: --";\n',
        "Ping Counter avoid fabricated zero",
    )
    header.write_text(h, encoding="utf-8")
    source.write_text(s, encoding="utf-8")
    print("Prepared Ping Counter to show -- until a live RakNet measurement arrives.")


def allow_astryx_app_process(root: Path) -> None:
    """Let the pinned BedrockTools runtime recognize ASTRYX's branded app process."""
    runtime = root / "src/core/Runtime.cpp"
    if not runtime.is_file():
        raise FileNotFoundError(f"Expected native runtime source is missing: {runtime}")
    content = runtime.read_text(encoding="utf-8")
    old = (
        '    return std::strcmp(command, "org.levimc.launcher") == 0\n'
        '        || std::strcmp(command, "org.levimc.launcher:minecraft") == 0\n'
        '        || std::strcmp(command, "com.mojang.minecraftpe") == 0;'
    )
    new = (
        '    return std::strcmp(command, "org.levimc.launcher") == 0\n'
        '        || std::strcmp(command, "org.levimc.launcher:minecraft") == 0\n'
        '        || std::strcmp(command, "com.afterdarkz.astryx") == 0\n'
        '        || std::strcmp(command, "com.afterdarkz.astryx:minecraft") == 0\n'
        '        || std::strcmp(command, "com.mojang.minecraftpe") == 0;'
    )
    count = content.count(old)
    if count != 1:
        raise RuntimeError(
            f"ASTRYX process identity patch: expected one launcherContext anchor, found {count}"
        )
    runtime.write_text(content.replace(old, new, 1), encoding="utf-8")
    print("Patched BedrockTools launcherContext for com.afterdarkz.astryx.")


def require_dlopen_hook(root: Path) -> None:
    """Fail module activation if the deferred Minecraft library-load hook is absent."""
    runtime = root / "src/core/Runtime.cpp"
    if not runtime.is_file():
        raise FileNotFoundError(f"Expected native runtime source is missing: {runtime}")
    content = runtime.read_text(encoding="utf-8")
    old = (
        '    if (!libdl) return true;\n'
        '    void* symbol = reinterpret_cast<void*>(bedrocktools::hooks::symbol(libdl, "dlopen"));\n'
        '    if (symbol) dlopenHook = bedrocktools::hooks::install(symbol, reinterpret_cast<void*>(dlopenDetour), reinterpret_cast<void**>(&dlopenOriginal));\n'
        '    bedrocktools::hooks::closeLibrary(libdl);\n'
        '    return true;'
    )
    new = (
        '    if (!libdl) return false;\n'
        '    void* symbol = reinterpret_cast<void*>(bedrocktools::hooks::symbol(libdl, "dlopen"));\n'
        '    if (!symbol) { bedrocktools::hooks::closeLibrary(libdl); return false; }\n'
        '    dlopenHook = bedrocktools::hooks::install(symbol, reinterpret_cast<void*>(dlopenDetour), reinterpret_cast<void**>(&dlopenOriginal));\n'
        '    bedrocktools::hooks::closeLibrary(libdl);\n'
        '    return dlopenHook != nullptr;'
    )
    if content.count(old) != 1:
        raise RuntimeError("ASTRYX dlopen hook patch: expected one deferred-load anchor")
    content = content.replace(old, new, 1)
    enable_old = '    install();\n    return true;'
    enable_new = '    return install();'
    if content.count(enable_old) != 1:
        raise RuntimeError("ASTRYX activation result patch: expected one Runtime::enable anchor")
    content = content.replace(enable_old, enable_new, 1)
    runtime.write_text(content, encoding="utf-8")
    print("Patched BedrockTools to report deferred-load and game-hook failures truthfully.")


def require_egl_frame_hook(root: Path) -> None:
    """Do not report the native runtime installed without its frame/render callback."""
    game_hooks = root / "src/core/GameHooks.cpp"
    if not game_hooks.is_file():
        raise FileNotFoundError(f"Expected game hook source is missing: {game_hooks}")
    content = game_hooks.read_text(encoding="utf-8")
    old = (
        "    hookEgl();\n"
        "    installed = tickOriginal != nullptr && clientUpdateOriginal != nullptr;\n"
    )
    new = (
        "    const bool eglHookInstalled = hookEgl();\n"
        "    installed = tickOriginal != nullptr && clientUpdateOriginal != nullptr && eglHookInstalled;\n"
    )
    count = content.count(old)
    if count != 1:
        raise RuntimeError(
            f"ASTRYX EGL frame hook patch: expected one install anchor, found {count}"
        )
    game_hooks.write_text(content.replace(old, new, 1), encoding="utf-8")
    print("Patched GameHooks to require a working eglSwapBuffers frame hook.")


def restrict_registry(registry: Path) -> None:
    content = registry.read_text(encoding="utf-8")
    registration = re.compile(r"registry\.emplace<([A-Za-z0-9_]+)>\(\);")
    found = set(registration.findall(content))
    missing = REQUIRED_MODULES - found
    if missing:
        raise RuntimeError(
            "Pinned source is missing required modules: " + ", ".join(sorted(missing))
        )

    kept: set[str] = set()
    output: list[str] = []
    for line in content.splitlines(keepends=True):
        match = registration.search(line)
        if not match:
            output.append(line)
            continue
        module_name = match.group(1)
        if module_name in ALLOWED_MODULES:
            output.append(line)
            kept.add(module_name)

    if not REQUIRED_MODULES <= kept:
        raise RuntimeError("One or more required module registrations were not retained")
    if kept - ALLOWED_MODULES:
        raise RuntimeError("An unapproved module registration survived")
    registry.write_text("".join(output), encoding="utf-8")
    print("Native modules retained:", ", ".join(sorted(kept)))
    print("Native modules excluded:", ", ".join(sorted(found - kept)))


def main() -> int:
    if len(sys.argv) != 2:
        print("usage: prepare_native_mod.py <BedrockTools checkout>", file=sys.stderr)
        return 2
    root = Path(sys.argv[1]).resolve()
    header = root / "include/bedrocktools/Version.hpp"
    registry = root / "src/modules/ModuleRegistry.cpp"
    package_script = root / "scripts/package_levipack.py"
    for path in (header, registry, package_script):
        if not path.is_file():
            raise FileNotFoundError(f"Expected upstream file is missing: {path}")

    package_text = package_script.read_text(encoding="utf-8")
    if not package_text or '"preload-native"' not in package_text:
        raise RuntimeError("Pinned source does not contain the expected native LeviPack packager")
    replace_metadata(header)
    add_fps_counter(root, registry)
    make_ping_counter_truthful(root)
    allow_astryx_app_process(root)
    require_dlopen_hook(root)
    require_egl_frame_hook(root)
    restrict_registry(registry)
    print("Prepared ASTRYX native mod source; target Bedrock: 1.26.60.x")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
