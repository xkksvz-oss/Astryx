#!/usr/bin/env python3
"""Prepare the pinned BedrockTools source as ASTRYX's safe native module set.

This is a build-time source transformation only. It never patches a Minecraft
APK and never changes the official game's files.
"""
from __future__ import annotations

import re
import sys
from pathlib import Path

ALLOWED_MODULES = {
    "FullbrightModule",
    "MotionBlurModule",
    "FogColorModule",
    "GlintColorModule",
    "TntTimerModule",
    "NoFogModule",
    "PingCounterModule",
    "BreakIndicatorModule",
    "PlayerCoordsModule",
    "CompassModule",
    "ArmorHudModule",
    "PotionHudModule",
    "WorldTimeModule",
    "TotemCounterModule",
    "ArrowCounterModule",
    "PotCounterModule",
    "SpeedDisplayModule",
    "DebugMenuModule",
    "ViewModelModule",
    "MapPreviewModule",
    "ChatHeadsModule",
    "ColoredLightsModule",
    "SwingModifierModule",
    "KeystrokesModule",
    "ThirdPersonNametagModule",
    "TablistModule",
    "ChunkBorderModule",
    "ZoomModule",
    "FreelookModule",
    "CinematicCameraModule",
    "BreadcrumbsModule",
    "LightOverlayModule",
    "ShulkerPreviewModule",
    "ConnectedGlassModule",
}
REQUIRED_MODULES = {
    "ArmorHudModule",
    "KeystrokesModule",
    "PingCounterModule",
    "TablistModule",
    "ZoomModule",
}
METADATA = {
    "Name": "ASTRYX",
    "Author": "Afterdarkz1 (based on BedrockTools by RadiantByte)",
    "Description": "ASTRYX native HUD and visual modules for Minecraft Bedrock on Android.",
    "Version": "0.1.0",
}


def replace_metadata(header: Path) -> None:
    text = header.read_text(encoding="utf-8")
    for key, value in METADATA.items():
        pattern = re.compile(
            rf'(^\\s*inline\\s+constexpr\\s+std::string_view\\s+{key}\\s*=\\s*")[^"]*(";) ',
            re.MULTILINE,
        )
        # Avoid depending on whitespace after the semicolon.
        pattern = re.compile(
            rf'(^\\s*inline\\s+constexpr\\s+std::string_view\\s+{key}\\s*=\\s*")[^"]*(";)\\s*$',
            re.MULTILINE,
        )
        text, count = pattern.subn(lambda m: m.group(1) + value + m.group(2), text)
        if count != 1:
            raise RuntimeError(f"Expected exactly one {key} metadata declaration; found {count}")
    header.write_text(text, encoding="utf-8")


def restrict_registry(registry: Path) -> None:
    text = registry.read_text(encoding="utf-8")
    found = set(re.findall(r"registry\\.emplace<([A-Za-z0-9_]+)>\\(\\);", text))
    missing = REQUIRED_MODULES - found
    if missing:
        raise RuntimeError("Pinned source is missing required modules: " + ", ".join(sorted(missing)))

    lines = text.splitlines(keepends=True)
    kept: set[str] = set()
    output: list[str] = []
    for line in lines:
        match = re.search(r"registry\\.emplace<([A-Za-z0-9_]+)>\\(\\);", line)
        if not match:
            output.append(line)
            continue
        module = match.group(1)
        if module in ALLOWED_MODULES:
            output.append(line)
            kept.add(module)

    if not REQUIRED_MODULES <= kept:
        raise RuntimeError("Required module registrations were not retained")
    if kept - ALLOWED_MODULES:
        raise RuntimeError("Unsafe or unapproved module registration survived")
    registry.write_text("".join(output), encoding="utf-8")
    print("Enabled native module registrations:", ", ".join(sorted(kept)))
    print("Excluded registrations:", ", ".join(sorted(found - kept)))


def main() -> int:
    if len(sys.argv) != 2:
        print("usage: prepare_native_mod.py <BedrockTools checkout>", file=sys.stderr)
        return 2
    root = Path(sys.argv[1]).resolve()
    header = root / "include/bedrocktools/Version.hpp"
    registry = root / "src/modules/ModuleRegistry.cpp"
    package_script = root / "scripts/package_mcmod.py"
    for path in (header, registry, package_script):
        if not path.is_file():
            raise FileNotFoundError(f"Expected upstream file is missing: {path}")

    package_text = package_script.read_text(encoding="utf-8")
    if '"1.26.7x.x"' not in package_text:
        raise RuntimeError("Pinned package is not explicitly targeting Bedrock 1.26.7x.x")
    replace_metadata(header)
    restrict_registry(registry)
    print("Prepared ASTRYX native module source.")
    print("Declared Bedrock compatibility: 1.26.7x.x only.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
