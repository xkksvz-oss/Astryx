#!/usr/bin/env python3
"""Prepare the pinned BedrockTools source as ASTRYX's native HUD module set."""
from __future__ import annotations

import re
import sys
from pathlib import Path

ALLOWED_MODULES = {
    "FullbrightModule", "MotionBlurModule", "FogColorModule", "GlintColorModule",
    "TntTimerModule", "NoFogModule", "PingCounterModule", "BreakIndicatorModule",
    "PlayerCoordsModule", "CompassModule", "ArmorHudModule", "PotionHudModule",
    "WorldTimeModule", "TotemCounterModule", "ArrowCounterModule", "PotCounterModule",
    "SpeedDisplayModule", "DebugMenuModule", "ViewModelModule", "MapPreviewModule",
    "ChatHeadsModule", "ColoredLightsModule", "SwingModifierModule",
    "KeystrokesModule", "ThirdPersonNametagModule", "TablistModule",
    "ChunkBorderModule", "ZoomModule", "FreelookModule", "CinematicCameraModule",
    "BreadcrumbsModule", "LightOverlayModule", "ShulkerPreviewModule",
    "ConnectedGlassModule",
}
REQUIRED_MODULES = {
    "ArmorHudModule", "KeystrokesModule", "PingCounterModule",
    "TablistModule", "ZoomModule",
}
METADATA = {
    "Name": "ASTRYX",
    "Author": "Afterdarkz1 (based on BedrockTools by RadiantByte)",
    "Description": "ASTRYX native HUD and visual modules for Minecraft Bedrock on Android.",
    "Version": "0.1.0",
}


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
    package_script = root / "scripts/package_mcmod.py"
    for path in (header, registry, package_script):
        if not path.is_file():
            raise FileNotFoundError(f"Expected upstream file is missing: {path}")

    package_text = package_script.read_text(encoding="utf-8")
    if '"1.26.7x.x"' not in package_text:
        raise RuntimeError("Pinned source is not marked for Bedrock 1.26.7x.x")
    replace_metadata(header)
    restrict_registry(registry)
    print("Prepared ASTRYX native mod source; target Bedrock: 1.26.7x.x")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
