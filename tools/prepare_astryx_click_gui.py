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
        '    private final Activity activity;\n    private final WindowManager windowManager;\n    private boolean isShowing = false;',
        'ASTRYX WindowManager field')
    # Reuse the template's existing visibility API and make it report the state
    # owned by the WindowManager attachment below. The previous generator inserted
    # a second isShowing() method, which made javac fail.
    lines = source.splitlines()
    getters = [i for i, line in enumerate(lines) if line.strip().startswith('public boolean isShowing()')]
    if len(getters) != 1:
        raise RuntimeError(f'ASTRYX visibility getter: expected one existing method, found {len(getters)}')
    start = getters[0]
    depth = 0
    end = None
    for i in range(start, len(lines)):
        depth += lines[i].count('{') - lines[i].count('}')
        if i > start and depth == 0:
            end = i
            break
    if end is None:
        raise RuntimeError('ASTRYX visibility getter: method body is unbalanced')
    lines[start:end + 1] = [
        '    public boolean isShowing() {',
        '        return isShowing;',
        '    }'
    ]
    source = '\\n'.join(lines) + '\\n'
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
        '        isShowing = true;',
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
        '        isShowing = false;',
    ]
    source = '\n'.join(lines) + '\n'
    source = replace_once(source,
        ' * ASTRYX\'s in-game ClickGUI. It is attached to MinecraftActivity\'s content root,\n * not launched as a separate Activity or SYSTEM_ALERT_WINDOW service. All module',
        ' * ASTRYX\'s in-game ClickGUI. It is hosted as a touchable TYPE_APPLICATION_PANEL\n * tokened to MinecraftActivity. It does not use SYSTEM_ALERT_WINDOW. All module',
        'ASTRYX ClickGUI documentation')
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
        '        drawText(canvas, "Ranuras visibles", contentLeft, contentTop + dp(116), dp(9), INK, true);',
        '        float gap = dp(8);',
        '        float cellWidth = (contentRight - contentLeft - gap * 2f) / 3f;',
        '        for (int slot = 1; slot <= 9; slot++) {',
        '            int index = slot - 1;',
        '            int column = index % 3;',
        '            int row = index / 3;',
        '            float cellLeft = contentLeft + column * (cellWidth + gap);',
        '            float cellTop = contentTop + dp(126) + row * dp(38);',
        '            RectF cell = hotbarSlotBounds[index];',
        '            cell.set(cellLeft, cellTop, cellLeft + cellWidth, cellTop + dp(34));',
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
def filter_unbacked_config_controls(source: str) -> str:
    source = replace_once(source,
        'import java.util.ArrayList;\nimport java.util.List;\nimport java.util.Locale;',
        'import java.util.ArrayList;\nimport java.util.HashMap;\nimport java.util.HashSet;\nimport java.util.List;\nimport java.util.Locale;\nimport java.util.Map;\nimport java.util.Set;',
        'native config key collection imports')
    source = replace_once(source,
        '        String category;\n    }',
        '        String category;\n        final Set<String> configKeys = new HashSet<>();\n        final Map<String, String> configValues = new HashMap<>();\n    }',
        'ModuleEntry native config values')
    source = replace_once(source,
        '                entry.description = object.optString("description", "");\n                entry.enabled = enabled;',
        '                entry.description = object.optString("description", "");\n                JSONArray nativeConfigs = object.optJSONArray("configs");\n                if (nativeConfigs != null) {\n                    for (int configIndex = 0; configIndex < nativeConfigs.length(); configIndex++) {\n                        JSONObject nativeConfig = nativeConfigs.optJSONObject(configIndex);\n                        if (nativeConfig == null) continue;\n                        String configKey = nativeConfig.optString("key", "");\n                        if (!configKey.isEmpty()) {\n                            entry.configKeys.add(configKey);\n                            entry.configValues.put(configKey, nativeConfig.optString("current_value", nativeConfig.optString("default_value", "")));\n                        }\n                    }\n                }\n                entry.enabled = enabled;',
        'load native module configuration keys')
    source = replace_once(source,
        '    private boolean hasConfig(String moduleId, JSONObject module) {',
        '    private boolean hasConfig(String moduleId, JSONObject module) {\n        Set<String> nativeKeys = new HashSet<>();\n        JSONArray nativeConfigs = module.optJSONArray("configs");\n        if (nativeConfigs != null) {\n            for (int i = 0; i < nativeConfigs.length(); i++) {\n                JSONObject config = nativeConfigs.optJSONObject(i);\n                if (config != null) {\n                    String key = config.optString("key", "");\n                    if (!key.isEmpty()) nativeKeys.add(key);\n                }\n            }\n        }',
        'hasConfig native key setup')
    source = replace_once(source,
        '                        String type = node.optString("type", "");\n                        if (isSupportedSetting(type)) return true;',
        '                        String type = node.optString("type", "");\n                        if (!isSupportedSetting(type)) continue;\n                        if ("toggle_group".equals(type)) {\n                            JSONArray options = node.optJSONArray("options");\n                            if (options == null) continue;\n                            for (int optionIndex = 0; optionIndex < options.length(); optionIndex++) {\n                                JSONObject option = options.optJSONObject(optionIndex);\n                                if (option == null) continue;\n                                String key = option.optString("key", option.optString("value", ""));\n                                if (nativeKeys.contains(key)) return true;\n                            }\n                        } else {\n                            String key = node.optString("key", "");\n                            if (("info".equals(type) || "section".equals(type)) || nativeKeys.contains(key)) {\n                                if (!"info".equals(type) && !"section".equals(type)) return true;\n                            }\n                        }',
        'hasConfig native key check')
    source = replace_once(source,
        '                        String type = node.optString("type", "");\n                        if (!isSupportedSetting(type)) continue;\n                        SettingEntry setting = new SettingEntry();',
        '                        String type = node.optString("type", "");\n                        if (!isSupportedSetting(type)) continue;\n                        String nodeKey = node.optString("key", "");\n                        if (!"info".equals(type) && !"section".equals(type) && !"toggle_group".equals(type) && !entry.configKeys.contains(nodeKey)) continue;\n                        SettingEntry setting = new SettingEntry();',
        'filter regular schema settings')
    source = replace_once(source,
        '                        setting.value = node.optString("current_value", node.optString("default_value", ""));',
        '                        setting.value = entry.configValues.containsKey(setting.key) ? entry.configValues.get(setting.key) : node.optString("current_value", node.optString("default_value", ""));',
        'use native current setting value')
    source = replace_once(source,
        '                                    if (optionKey.isEmpty()) continue;\n                                    SettingEntry toggle = new SettingEntry();',
        '                                    if (optionKey.isEmpty() || !entry.configKeys.contains(optionKey)) continue;\n                                    SettingEntry toggle = new SettingEntry();',
        'filter group options to registered native keys')
    source = replace_once(source,
        '                                    toggle.value = option.optString("current_value", "true");',
        '                                    toggle.value = entry.configValues.getOrDefault(optionKey, option.optString("current_value", "true"));',
        'use native group setting values')
    source = replace_once(source,
        '            if (settings.isEmpty()) loadLegacySettings(entry.id);',
        '            settings.removeIf(setting -> ("info".equals(setting.type) || "section".equals(setting.type)) && !hasFollowingNativeSetting(setting));\n            if (settings.isEmpty()) loadLegacySettings(entry.id);',
        'remove unbacked informational-only schema output')
    source = replace_once(source,
        '    private void loadLegacySettings(String moduleId) {',
        '    private boolean hasFollowingNativeSetting(SettingEntry marker) {\n        int index = settings.indexOf(marker);\n        for (int i = index + 1; i < settings.size(); i++) {\n            String type = settings.get(i).type;\n            if ("section".equals(type)) break;\n            if (!"info".equals(type)) return true;\n        }\n        return false;\n    }\n\n    private void loadLegacySettings(String moduleId) {',
        'avoid decorative section/info settings')
    return source
def add_home_page(source: str) -> str:
    for old, new, expected, label in [
        ('panel.top + dp(74)', 'panel.top + dp(58)', 2, 'compact navigation top'),
        ('i * dp(48)', 'i * dp(36)', 3, 'compact navigation spacing'),
        ('float navHeight = dp(42);', 'float navHeight = dp(32);', 1, 'compact navigation height'),
        ('+ dp(42));', '+ dp(32));', 1, 'compact navigation hitbox'),
        ('y + dp(26), dp(9), nav.equals(page)', 'y + dp(22), dp(9), nav.equals(page)', 1, 'compact navigation label'),
    ]:
        count = source.count(old)
        if count != expected:
            raise RuntimeError(f'{label}: expected {expected} anchors, found {count}')
        source = source.replace(old, new)
    source = replace_once(source,
        'private static final String[] PAGES = {"HUD", "VISUAL", "MOVEMENT", "APPS", "INFO", "CONF"};',
        'private static final String[] PAGES = {"HOME", "HUD", "VISUAL", "MOVEMENT", "APPS", "INFO", "CONF"};',
        'ASTRYX Home navigation entry')
    source = replace_once(source,
        '    private String page = "HUD";',
        '    private String page = "HOME";',
        'ASTRYX Home initial page')
    source = replace_once(source,
        '        if ("HUD".equals(page) || "VISUAL".equals(page) || "MOVEMENT".equals(page)) {\n            drawModules(canvas);',
        '        if ("HOME".equals(page)) {\n            drawHome(canvas);\n        } else if ("HUD".equals(page) || "VISUAL".equals(page) || "MOVEMENT".equals(page)) {\n            drawModules(canvas);',
        'ASTRYX Home content renderer')
    home = [
        '    private void drawHome(Canvas canvas) {',
        '        float y = contentTop + dp(14);',
        '        drawText(canvas, "ASTRYX", contentLeft, y + dp(28), dp(28), GOLD, true);',
        '        drawText(canvas, "by Afterdarkz1", contentLeft, y + dp(52), dp(11), INK, true);',
        '        drawText(canvas, "IN-GAME CLIENT · BEDROCK ANDROID", contentLeft, y + dp(82), dp(8), MUTED, false);',
        '        RectF status = new RectF(contentLeft, y + dp(108), contentRight, y + dp(158));',
        '        paint.setColor(0xFFF9FAFC);',
        '        canvas.drawRoundRect(status, dp(10), dp(10), paint);',
        '        paint.setColor(BORDER);',
        '        paint.setStyle(Paint.Style.STROKE);',
        '        canvas.drawRoundRect(status, dp(10), dp(10), paint);',
        '        paint.setStyle(Paint.Style.FILL);',
        '        drawText(canvas, modulesAvailable ? "PUENTE NATIVO CONECTADO" : "ESPERANDO PRELOADER", status.left + dp(12), status.top + dp(20), dp(8), modulesAvailable ? GOLD : MUTED, true);',
        '        drawText(canvas, modules.size() + " módulos compatibles registrados", status.left + dp(12), status.top + dp(38), dp(8), INK, false);',
        '        drawText(canvas, "Abre HUD, VISUAL o MOVEMENT para administrar los módulos.", contentLeft, y + dp(188), dp(8), MUTED, false);',
        '        drawText(canvas, "Las opciones aparecen solo cuando el módulo expone una clave nativa.", contentLeft, y + dp(206), dp(8), MUTED, false);',
        '    }',
        ''
    ]
    source = replace_once(source, '    private void drawInfo(Canvas canvas) {', '\n'.join(home) + '\n    private void drawInfo(Canvas canvas) {', 'ASTRYX Home renderer insertion')
    return source
def track_live_setting_values(source: str) -> str:
    source = replace_once(source,
        '    private void loadLegacySettings(String moduleId) {',
        '    private void rememberSettingValue(String key, String value) {\n        for (ModuleEntry entry : modules) {\n            if (entry.id.equals(editingModuleId)) {\n                entry.configValues.put(key, value);\n                return;\n            }\n        }\n    }\n\n    private void loadLegacySettings(String moduleId) {',
        'ASTRYX live config state helper')
    old = '            ExternalModBridge.setExternalModConfig(editingModuleId, setting.key, setting.value);'
    count = source.count(old)
    if count != 3:
        raise RuntimeError(f'ASTRYX setting update: expected 3 value callbacks, found {count}')
    source = source.replace(old, '            rememberSettingValue(setting.key, setting.value);\n' + old)
    source = replace_once(source,
        '            ExternalModBridge.setExternalModConfig(editingModuleId, setting.key, setting.actionValue);',
        '            rememberSettingValue(setting.key, setting.actionValue);\n            ExternalModBridge.setExternalModConfig(editingModuleId, setting.key, setting.actionValue);',
        'ASTRYX action setting state')
    return source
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
    java_source = filter_unbacked_config_controls(java_source)
    java_source = add_home_page(java_source)
    java_source = track_live_setting_values(java_source)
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
