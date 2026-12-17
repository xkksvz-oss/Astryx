#!/usr/bin/env python3
"""Install the ASTRYX in-game ClickGUI into the pinned LeviLauncher host."""
from __future__ import annotations

import base64
import gzip
import sys
from pathlib import Path

APP = "app/src/main"
GUI_TEMPLATE = Path(__file__).resolve().parent / "templates" / "AstryxClickGui.java.gz.b64"
GUI_TARGET = f"{APP}/java/org/levimc/launcher/core/mods/inbuilt/overlay/AstryxClickGui.java"
OVERLAY_MANAGER = f"{APP}/java/org/levimc/launcher/core/mods/inbuilt/overlay/InbuiltOverlayManager.java"


def replace_once(content: str, old: str, new: str, label: str) -> str:
    count = content.count(old)
    if count != 1:
        raise RuntimeError(f"{label}: expected one anchor, found {count}")
    return content.replace(old, new, 1)


def patch_overlay_manager(content: str) -> str:
    content = replace_once(
        content,
        "    private ModMenuOverlay modMenuOverlay;\n",
        "    private ModMenuOverlay modMenuOverlay;\n    private AstryxClickGui astryxClickGui;\n",
        "ASTRYX ClickGUI field",
    )
    getter = (
        "    private AstryxClickGui getOrCreateAstryxClickGui() {\n"
        "        if (astryxClickGui == null) astryxClickGui = new AstryxClickGui(activity);\n"
        "        return astryxClickGui;\n"
        "    }\n\n"
    )
    content = replace_once(content, "    public void showModMenu() {\n",
                           getter + "    public void showModMenu() {\n", "ASTRYX ClickGUI factory")

    content = replace_once(
        content,
        "            getOrCreateModMenuOverlay().show();\n",
        "            getOrCreateAstryxClickGui().show();\n",
        "show ASTRYX ClickGUI",
    )
    content = replace_once(
        content,
        "            if (modMenuOverlay != null && modMenuOverlay.isShowing()) {\n                modMenuOverlay.hide();\n            }\n",
        "            if (astryxClickGui != null && astryxClickGui.isShowing()) astryxClickGui.hide();\n"
        "            if (modMenuOverlay != null && modMenuOverlay.isShowing()) modMenuOverlay.hide();\n",
        "hide ASTRYX ClickGUI",
    )
    content = replace_once(
        content,
        "            ModMenuOverlay overlay = getOrCreateModMenuOverlay();\n"
        "            if (overlay.isShowing()) {\n"
        "                modMenuOpenedFromButton = false;\n"
        "                overlay.hide();\n"
        "            } else {\n"
        "                releaseKeybinds();\n"
        "                modMenuOpenedFromButton = true;\n"
        "                overlay.show();\n"
        "            }\n",
        "            AstryxClickGui overlay = getOrCreateAstryxClickGui();\n"
        "            if (overlay.isShowing()) {\n"
        "                modMenuOpenedFromButton = false;\n"
        "                overlay.hide();\n"
        "            } else {\n"
        "                releaseKeybinds();\n"
        "                modMenuOpenedFromButton = true;\n"
        "                overlay.show();\n"
        "            }\n",
        "toggle ASTRYX ClickGUI",
    )
    content = replace_once(
        content,
        "    public boolean isModMenuShowing() {\n"
        "        return modMenuOverlay != null && modMenuOverlay.isShowing();\n"
        "    }\n",
        "    public boolean isModMenuShowing() {\n"
        "        return (astryxClickGui != null && astryxClickGui.isShowing()) ||\n"
        "                (modMenuOverlay != null && modMenuOverlay.isShowing());\n"
        "    }\n",
        "ASTRYX ClickGUI visibility",
    )
    content = replace_once(
        content,
        "        if (!active) {\n            runtimeHandler.removeCallbacks(runtimeUpdate);\n",
        "        if (!active) {\n"
        "            if (astryxClickGui != null) astryxClickGui.hide();\n"
        "            runtimeHandler.removeCallbacks(runtimeUpdate);\n",
        "ASTRYX ClickGUI pause lifecycle",
    )
    content = replace_once(
        content,
        "    public void hideAllOverlays() {\n        disposed = true;\n        activityActive = false;\n",
        "    public void hideAllOverlays() {\n"
        "        disposed = true;\n"
        "        activityActive = false;\n"
        "        if (astryxClickGui != null) astryxClickGui.hide();\n",
        "ASTRYX ClickGUI destroy lifecycle",
    )
    return content


def main() -> int:
    if len(sys.argv) != 2:
        print("usage: prepare_astryx_click_gui.py <LeviLauncher checkout>", file=sys.stderr)
        return 2
    root = Path(sys.argv[1]).resolve()
    if not GUI_TEMPLATE.is_file():
        raise FileNotFoundError(f"ASTRYX ClickGUI template missing: {GUI_TEMPLATE}")
    java_source = gzip.decompress(
        base64.b64decode(GUI_TEMPLATE.read_text(encoding="ascii").strip(), validate=True)
    ).decode("utf-8")
    gui_path = root / GUI_TARGET
    gui_path.parent.mkdir(parents=True, exist_ok=True)
    gui_path.write_text(java_source, encoding="utf-8")

    manager_path = root / OVERLAY_MANAGER
    if not manager_path.is_file():
        raise FileNotFoundError(f"Required upstream file missing: {manager_path}")
    manager_before = manager_path.read_text(encoding="utf-8")
    manager_after = patch_overlay_manager(manager_before)
    if manager_after == manager_before:
        raise RuntimeError("ASTRYX ClickGUI patch made no changes")
    manager_path.write_text(manager_after, encoding="utf-8")
    print("Installed ASTRYX ClickGUI and connected show/toggle/pause/destroy lifecycle.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
