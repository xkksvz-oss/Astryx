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


def adapt_java_source(source: str) -> str:
    lines = source.splitlines()
    import_anchor = 'import android.graphics.RectF;'
    if lines.count(import_anchor) != 1: raise RuntimeError('ASTRYX imports: anchor mismatch')
    insert_at = lines.index(import_anchor) + 1
    lines[insert_at:insert_at] = [
        'import android.graphics.PixelFormat;',
        'import android.view.Gravity;',
        'import android.view.WindowManager;',
    ]
    source = '\n'.join(lines) + '\n'
    source = replace_once(source,
        '    private final Activity activity;',
        '    private final Activity activity;\n    private final WindowManager windowManager;',
        'ASTRYX WindowManager field')
    source = replace_once(source,
        '        this.activity = activity;',
        '        this.activity = activity;\n        this.windowManager = (WindowManager) activity.getSystemService(Activity.WINDOW_SERVICE);',
        'ASTRYX WindowManager initialization')
    lines = source.splitlines()
    root_anchor = '        ViewGroup root = activity.findViewById(android.R.id.content);'
    if lines.count(root_anchor) != 1: raise RuntimeError('ASTRYX show: root anchor mismatch')
    idx = lines.index(root_anchor)
    lines[idx:idx + 2] = [
        '        loadModules();',
        '        WindowManager.LayoutParams params = new WindowManager.LayoutParams(',
        '                WindowManager.LayoutParams.MATCH_PARENT,',
        '                WindowManager.LayoutParams.MATCH_PARENT,',
        '                WindowManager.LayoutParams.TYPE_APPLICATION_PANEL,',
        '                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL',
        '                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN',
        '                        | WindowManager.LayoutParams.FLAG_FULLSCREEN,',
        '                PixelFormat.TRANSLUCENT);',
        '        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {',
        '            params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;',
        '        }',
        '        params.gravity = Gravity.CENTER;',
        '        params.token = activity.getWindow().getDecorView().getWindowToken();',
    ]
    # The original loadModules() now appears twice; keep the newly inserted call only.
    load_lines = [i for i, line in enumerate(lines) if line == '        loadModules();']
    if len(load_lines) != 2: raise RuntimeError('ASTRYX show: expected duplicate loadModules anchor')
    del lines[load_lines[1]]
    source = '\n'.join(lines) + '\n'
    lines = source.splitlines()
    add_anchor = '            root.addView(this, new FrameLayout.LayoutParams('
    if lines.count(add_anchor) != 1: raise RuntimeError('ASTRYX show: addView anchor mismatch')
    idx = lines.index(add_anchor) - 1
    lines[idx:idx + 5] = [
        '        if (getParent() == null) {',
        '            try {',
        '                windowManager.addView(this, params);',
        '            } catch (RuntimeException error) {',
        '                android.util.Log.e("ASTRYX", "Could not attach in-game ClickGUI", error);',
        '                return;',
        '            }',
        '        }',
    ]
    source = '\n'.join(lines) + '\n'
    lines = source.splitlines()
    hide_anchor = '    public void hide() {'
    if lines.count(hide_anchor) != 1: raise RuntimeError('ASTRYX hide: method anchor mismatch')
    idx = lines.index(hide_anchor)
    end = next(i for i in range(idx + 1, len(lines)) if lines[i] == '    }')
    lines[end:end] = [
        '        if (getParent() != null) {',
        '            try {',
        '                windowManager.removeView(this);',
        '            } catch (RuntimeException error) {',
        '                android.util.Log.w("ASTRYX", "ClickGUI panel was already detached", error);',
        '            }',
        '        }',
    ]
    source = '\n'.join(lines) + '\n'
    source = replace_once(source,
        '                entry.name = name;',
        '                entry.name = "ArmorHUD".equalsIgnoreCase(name) ? "Armor" : name;',
        'Armor display label')
    return source
def add_slot_manager_controls(source: str) -> str:
    lines = source.splitlines()
    field = '    private final RectF slotManagerBounds = new RectF();'
    if lines.count(field) != 1: raise RuntimeError('Slot Manager field anchor mismatch')
    i = lines.index(field) + 1
    lines[i:i] = [
        '    private final RectF[] hotbarSlotBounds = {',
        '            new RectF(), new RectF(), new RectF(),',
        '            new RectF(), new RectF(), new RectF(),',
        '            new RectF(), new RectF(), new RectF()',
        '    };',
    ]
    source = '\n'.join(lines) + '\n'
    source = replace_once(source,
        '        boolean enabled = InbuiltModManager.getInstance(activity).resolveInbuiltModEnabled(ModIds.HOTBAR_SLOT, false);',
        '        InbuiltModManager manager = InbuiltModManager.getInstance(activity);\n        boolean enabled = manager.resolveInbuiltModEnabled(ModIds.HOTBAR_SLOT, false);',
        'Slot Manager manager reference')
    lines = source.splitlines()
    app_anchor = '        drawText(canvas, "Al activarlo, aparecen los botones de ranura sobre el juego.", contentLeft, contentTop + dp(105), dp(8), MUTED, false);'
    if lines.count(app_anchor) != 1: raise RuntimeError('Slot Manager grid insertion anchor mismatch')
    i = lines.index(app_anchor) + 1
    lines[i:i] = [
        '        drawText(canvas, "Ranuras visibles", contentLeft, contentTop + dp(132), dp(9), INK, true);',
        '        float gap = dp(8);',
        '        float cellWidth = (contentRight - contentLeft - gap * 2f) / 3f;',
        '        for (int slot = 1; slot <= 9; slot++) {',
        '            int index = slot - 1;',
        '            int column = index % 3;',
        '            int row = index / 3;',
        '            float cellLeft = contentLeft + column * (cellWidth + gap);',
        '            float cellTop = contentTop + dp(142) + row * dp(48);',
        '            RectF cell = hotbarSlotBounds[index];',
        '            cell.set(cellLeft, cellTop, cellLeft + cellWidth, cellTop + dp(40));',
        '            boolean slotEnabled = manager.isHotbarSlotEnabled(slot);',
        '            paint.setColor(slotEnabled ? 0xFFFFF8E8 : 0xFFF9FAFC);',
        '            canvas.drawRoundRect(cell, dp(9), dp(9), paint);',
        '            paint.setStyle(Paint.Style.STROKE);',
        '            paint.setStrokeWidth(dp(1));',
        '            paint.setColor(slotEnabled ? GOLD : BORDER);',
        '            canvas.drawRoundRect(cell, dp(9), dp(9), paint);',
        '            paint.setStyle(Paint.Style.FILL);',
        '            drawText(canvas, "Slot " + slot, cell.left + dp(11), cell.centerY() + dp(4), dp(9), slotEnabled ? GOLD : MUTED, true);',
        '        }',
    ]
    source = '\n'.join(lines) + '\n'
    lines = source.splitlines()
    conf_anchor = '            if ("CONF".equals(page) && resetBounds.contains(x, y)) {'
    if lines.count(conf_anchor) != 1: raise RuntimeError('Slot Manager click insertion anchor mismatch')
    i = lines.index(conf_anchor)
    lines[i:i] = [
        '            if ("APPS".equals(page)) {',
        '                for (int slot = 1; slot <= 9; slot++) {',
        '                    if (hotbarSlotBounds[slot - 1].contains(x, y)) {',
        '                        toggleHotbarSlot(slot);',
        '                        invalidate();',
        '                        return;',
        '                    }',
        '                }',
        '            }',
    ]
    source = '\n'.join(lines) + '\n'
    lines = source.splitlines()
    reset_anchor = '    private void resetModules() {'
    if lines.count(reset_anchor) != 1: raise RuntimeError('Slot Manager helper insertion anchor mismatch')
    i = lines.index(reset_anchor)
    lines[i:i] = [
        '    private void toggleHotbarSlot(int slot) {',
        '        InbuiltModManager manager = InbuiltModManager.getInstance(activity);',
        '        manager.setHotbarSlotEnabled(slot, !manager.isHotbarSlotEnabled(slot));',
        '        InbuiltOverlayManager overlayManager = InbuiltOverlayManager.getInstance();',
        '        if (overlayManager != null && manager.resolveInbuiltModEnabled(ModIds.HOTBAR_SLOT, false)) {',
        '            overlayManager.refreshHotbarSlots();',
        '        }',
        '    }',
        ''
    ]
    return '\n'.join(lines) + '\n'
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
    java_source = adapt_java_source(java_source)
    java_source = add_slot_manager_controls(java_source)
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
