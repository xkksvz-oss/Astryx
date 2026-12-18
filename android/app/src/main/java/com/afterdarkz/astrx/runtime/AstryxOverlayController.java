package com.afterdarkz.astrx.runtime;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Choreographer;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.levimc.launcher.core.mods.inbuilt.ExternalModBridge;

final class AstryxOverlayController {
    private static final String PREFS = "astryx_embedded_hud";
    private static final String KEY_CLOCK = "clock";
    private static final String KEY_SESSION = "session";
    private static final String KEY_TAG = "tag";

    private final Activity activity;
    private final WindowManager windows;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final SharedPreferences preferences;
    private final boolean nativeReady;
    private final long sessionStart = SystemClock.elapsedRealtime();

    private final Runnable hudRefresh = new Runnable() {
        @Override public void run() {
            if (!attached || disposed) return;
            if (hudView != null) hudView.invalidate();
            if (panelView != null) panelView.invalidate();
            refreshExternalButtons();
            main.postDelayed(this, 250L);
        }
    };

    private View hudView;
    private View floatingButton;
    private View panelView;
    private final Map<String, TouchButton> touchButtons = new HashMap<>();
    private boolean attached;
    private boolean resumed;
    private boolean panelVisible;
    private boolean disposed;
    private long lastFrameNanos;

    private final Choreographer.FrameCallback frameCallback = new Choreographer.FrameCallback() {
        @Override public void doFrame(long frameTimeNanos) {
            if (!attached || disposed) return;
            lastFrameNanos = frameTimeNanos;
            AstryxNative.onFrame(frameTimeNanos);
            Choreographer.getInstance().postFrameCallback(this);
        }
    };

    AstryxOverlayController(Activity activity, boolean nativeReady) {
        this.activity = activity;
        this.nativeReady = nativeReady;
        this.windows = (WindowManager) activity.getSystemService(Activity.WINDOW_SERVICE);
        this.preferences = activity.getSharedPreferences(PREFS, Activity.MODE_PRIVATE);
    }

    private int dp(float value) {
        return (int) (value * activity.getResources().getDisplayMetrics().density + 0.5f);
    }

    private WindowManager.LayoutParams params(int width, int height, int flags) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                width, height,
                WindowManager.LayoutParams.TYPE_APPLICATION_PANEL,
                flags | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                android.graphics.PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.START;
        p.token = activity.getWindow().getDecorView().getWindowToken();
        return p;
    }

    void onResume() {
        resumed = true;
        attach();
    }

    void attach() {
        if (!resumed || attached || disposed || activity.isFinishing()) return;
        View decor = activity.getWindow().getDecorView();
        if (decor.getWindowToken() == null) {
            decor.postDelayed(() -> { if (resumed) attach(); }, 120L);
            return;
        }

        try {
            hudView = new HudView();
            WindowManager.LayoutParams hudParams = params(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
            windows.addView(hudView, hudParams);

            floatingButton = new FloatingButton();
            WindowManager.LayoutParams buttonParams = params(dp(48), dp(48),
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL);
            buttonParams.x = Math.max(dp(8),
                    activity.getResources().getDisplayMetrics().widthPixels - dp(60));
            buttonParams.y = dp(90);
            windows.addView(floatingButton, buttonParams);

            attached = true;
            main.removeCallbacks(hudRefresh);
            main.post(hudRefresh);
            Choreographer.getInstance().postFrameCallback(frameCallback);
            invalidateHud();
            LogBridge.info("ASTRYX in-process HUD attached");
        } catch (RuntimeException error) {
            removeView(floatingButton);
            removeView(hudView);
            floatingButton = null;
            hudView = null;
            attached = false;
            LogBridge.error("ASTRYX could not attach to Minecraft Activity", error);
        }
    }

    void detach() {
        resumed = false;
        if (!attached) return;
        attached = false;
        main.removeCallbacks(hudRefresh);
        Choreographer.getInstance().removeFrameCallback(frameCallback);
        closePanel();
        removeView(floatingButton);
        removeView(hudView);
        for (TouchButton button : touchButtons.values()) removeView(button);
        touchButtons.clear();
        floatingButton = null;
        hudView = null;
    }

    void dispose() {
        detach();
        disposed = true;
    }

    private void removeView(View view) {
        if (view == null) return;
        try { windows.removeView(view); }
        catch (RuntimeException ignored) {}
    }

    private void openPanel() {
        if (!attached || panelVisible || disposed) return;
        panelView = new PanelView();
        WindowManager.LayoutParams p = params(dp(300), dp(350),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL);
        int screenWidth = activity.getResources().getDisplayMetrics().widthPixels;
        int screenHeight = activity.getResources().getDisplayMetrics().heightPixels;
        p.x = Math.max(dp(8), (screenWidth - dp(300)) / 2);
        p.y = Math.max(dp(70), (screenHeight - dp(350)) / 2);
        try {
            windows.addView(panelView, p);
            panelVisible = true;
        } catch (RuntimeException error) {
            panelView = null;
            panelVisible = false;
            LogBridge.error("ASTRYX panel attach failed", error);
        }
    }

    private void closePanel() {
        removeView(panelView);
        panelView = null;
        panelVisible = false;
    }

    private void invalidateHud() {
        if (hudView != null) hudView.postInvalidate();
        if (panelView != null) panelView.postInvalidate();
    }

    /** Mirrors buttons registered by native modules, without relying on LeviLauncher's overlay host. */
    private void refreshExternalButtons() {
        if (!attached || disposed) return;
        final Set<String> visibleIds = new HashSet<>();
        final int count = ExternalModBridge.getExternalButtonCount();
        int visibleIndex = 0;
        for (int i = 0; i < count; i++) {
            final JSONObject info;
            try {
                info = new JSONObject(ExternalModBridge.getExternalButtonInfo(i));
            } catch (Exception ignored) {
                continue;
            }
            final String id = info.optString("button_id", "");
            if (id.isEmpty() || !info.optBoolean("default_visible", true)
                    || !info.optBoolean("module_enabled", false)) continue;

            visibleIds.add(id);
            TouchButton button = touchButtons.get(id);
            WindowManager.LayoutParams p = params(dp(56), dp(56),
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL);
            p.gravity = Gravity.BOTTOM | Gravity.END;
            p.x = dp(14);
            p.y = dp(144 + visibleIndex * 66);
            try {
                if (button == null) {
                    button = new TouchButton(info);
                    windows.addView(button, p);
                    touchButtons.put(id, button);
                } else {
                    button.updateInfo(info);
                    windows.updateViewLayout(button, p);
                }
                visibleIndex++;
            } catch (RuntimeException error) {
                LogBridge.error("ASTRYX native button attach failed: " + id, error);
                if (button != null) {
                    removeView(button);
                    touchButtons.remove(id);
                }
            }
        }

        ArrayList<String> stale = new ArrayList<>();
        for (String id : touchButtons.keySet()) {
            if (!visibleIds.contains(id)) stale.add(id);
        }
        for (String id : stale) removeView(touchButtons.remove(id));
    }

    private boolean enabled(String key, boolean fallback) {
        return preferences.getBoolean(key, fallback);
    }

    private void toggle(String key, boolean fallback) {
        preferences.edit().putBoolean(key, !enabled(key, fallback)).apply();
        invalidateHud();
    }

    private String elapsed() {
        long seconds = Math.max(0L, (SystemClock.elapsedRealtime() - sessionStart) / 1000L);
        return String.format(java.util.Locale.ROOT, "%02d:%02d:%02d",
                seconds / 3600L, (seconds / 60L) % 60L, seconds % 60L);
    }

    private final class TouchButton extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF bounds = new RectF();
        private String buttonId;
        private String title;
        private String label;
        private int behavior;
        private int normalColor;
        private int activeColor;
        private int borderColor;
        private int textColor;
        private boolean active;
        private Bitmap icon;

        TouchButton(JSONObject info) {
            super(activity);
            setLayerType(View.LAYER_TYPE_SOFTWARE, null);
            updateInfo(info);
        }

        void updateInfo(JSONObject info) {
            buttonId = info.optString("button_id", "");
            title = info.optString("display_name", "Module");
            label = info.optString("label", title);
            behavior = info.optInt("behavior", 0);
            JSONObject style = info.optJSONObject("style");
            normalColor = style == null ? 0xDD30384E : style.optInt("normal_bg_color", 0xDD30384E);
            activeColor = style == null ? 0xEE5669C5 : style.optInt("active_bg_color", 0xEE5669C5);
            borderColor = style == null ? 0xFF343B50 : style.optInt("border_color", 0xFF343B50);
            textColor = style == null ? Color.WHITE : style.optInt("text_color", Color.WHITE);
            if (Color.alpha(normalColor) < 80) normalColor = 0xDD30384E;
            if (Color.alpha(activeColor) < 80) activeColor = 0xEE5669C5;
            loadIcon();
            invalidate();
        }

        private void loadIcon() {
            icon = null;
            if (buttonId == null || buttonId.isEmpty()) return;
            byte[] bytes = ExternalModBridge.getExternalButtonIconBytes(
                    buttonId, dp(40), dp(40), active);
            if (bytes != null && bytes.length > 0) {
                icon = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
            }
        }

        private void dispatch(int event, float value) {
            if (buttonId != null && !buttonId.isEmpty()) {
                ExternalModBridge.dispatchExternalButtonEvent(buttonId, event, value);
            }
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            bounds.set(dp(2), dp(2), getWidth() - dp(2), getHeight() - dp(2));
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(active ? activeColor : normalColor);
            canvas.drawRoundRect(bounds, dp(13), dp(13), paint);
            if (Color.alpha(borderColor) > 0) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dp(1));
                paint.setColor(borderColor);
                canvas.drawRoundRect(bounds, dp(13), dp(13), paint);
            }
            paint.setStyle(Paint.Style.FILL);
            if (icon != null) {
                RectF iconRect = new RectF(
                        getWidth() * 0.18f, getHeight() * 0.18f,
                        getWidth() * 0.82f, getHeight() * 0.82f);
                canvas.drawBitmap(icon, null, iconRect, paint);
            } else {
                paint.setColor(textColor == 0 ? Color.WHITE : textColor);
                paint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTextSize(dp(13));
                String shown = label == null || label.isEmpty() ? title : label;
                if (shown.length() > 8) shown = shown.substring(0, 8);
                canvas.drawText(shown, getWidth() / 2f,
                        getHeight() / 2f - (paint.ascent() + paint.descent()) / 2f, paint);
            }
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    if (behavior == 1) dispatch(1, 1f); // ButtonEvent.Down
                    return true;
                case MotionEvent.ACTION_UP:
                    if (behavior == 2) { // ButtonBehavior.Toggle
                        active = !active;
                        dispatch(3, active ? 1f : 0f); // ButtonEvent.StateChanged
                        loadIcon();
                    } else if (behavior == 1) {
                        dispatch(2, 0f); // ButtonEvent.Up
                    } else {
                        dispatch(0, 1f); // ButtonEvent.Click
                    }
                    invalidate();
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    if (behavior == 1) dispatch(2, 0f);
                    return true;
                default:
                    return true;
            }
        }
    }

    private final class FloatingButton extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float downX, downY;
        FloatingButton() { super(activity); setLayerType(View.LAYER_TYPE_SOFTWARE, null); }
        @Override protected void onDraw(Canvas canvas) {
            float r = getWidth() * 0.5f;
            paint.setColor(0xEEDCE7FF);
            paint.setShadowLayer(dp(6), 0, dp(2), 0x44000000);
            canvas.drawCircle(r, r, r - dp(2), paint);
            paint.clearShadowLayer();
            paint.setColor(0xFF4356A8);
            paint.setTextSize(dp(25));
            paint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            paint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText("✦", r, r + dp(9), paint);
        }
        @Override public boolean onTouchEvent(MotionEvent event) {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                downX = event.getX(); downY = event.getY(); return true;
            }
            if (event.getAction() == MotionEvent.ACTION_UP) {
                if (Math.abs(event.getX() - downX) < dp(12)
                        && Math.abs(event.getY() - downY) < dp(12)) {
                    if (panelVisible) closePanel(); else openPanel();
                }
                return true;
            }
            return event.getAction() == MotionEvent.ACTION_MOVE
                    || event.getAction() == MotionEvent.ACTION_CANCEL;
        }
    }

    private final class HudView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final NativeHudRenderer nativeRenderer = new NativeHudRenderer(activity);
        HudView() { super(activity); }
        @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
            super.onSizeChanged(width, height, oldWidth, oldHeight);
            nativeRenderer.setSurfaceSize(width, height);
        }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            nativeRenderer.draw(canvas);
            float x = dp(12), y = dp(48), line = dp(20), width = dp(150);
            int count = (enabled(KEY_TAG, true) ? 1 : 0)
                    + (enabled(KEY_CLOCK, false) ? 1 : 0)
                    + (enabled(KEY_SESSION, false) ? 1 : 0);
            if (count == 0) return;
            paint.setColor(0xC91B2235);
            canvas.drawRoundRect(new RectF(x, y, x + width, y + dp(12) + count * line),
                    dp(10), dp(10), paint);
            paint.setColor(Color.WHITE);
            paint.setTextSize(dp(11));
            paint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            float baseline = y + dp(22);
            if (enabled(KEY_TAG, true)) {
                canvas.drawText("ASTRYX  ·  " + (nativeReady ? "NATIVE" : "JAVA"), x + dp(10), baseline, paint);
                baseline += line;
            }
            paint.setTypeface(android.graphics.Typeface.DEFAULT);
            if (enabled(KEY_CLOCK, false)) {
                canvas.drawText("Hora  " + new java.text.SimpleDateFormat(
                        "HH:mm", java.util.Locale.getDefault()).format(new java.util.Date()),
                        x + dp(10), baseline, paint);
                baseline += line;
            }
            if (enabled(KEY_SESSION, false)) {
                canvas.drawText("Sesión  " + elapsed(), x + dp(10), baseline, paint);
            }
        }
    }

    private final class PanelView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF row = new RectF();
        private int scrollOffset;
        private float touchStartY;
        private int touchStartScroll;
        private boolean dragged;
        private String selectedModuleId;
        private String selectedModuleName;
        private int configScrollOffset;
        PanelView() { super(activity); setLayerType(View.LAYER_TYPE_SOFTWARE, null); }

        private JSONArray modules() {
            try {
                String payload = ExternalModBridge.getExternalModsInfo();
                return payload == null ? new JSONArray() : new JSONArray(payload);
            } catch (Exception ignored) {
                return new JSONArray();
            }
        }

        private JSONObject findModule(String id) {
            JSONArray items = modules();
            for (int i = 0; i < items.length(); i++) {
                JSONObject item = items.optJSONObject(i);
                if (item != null && id.equals(item.optString("module_id", ""))) return item;
            }
            return null;
        }

        private String legacyConfigValue(JSONArray legacy, String key) {
            if (legacy == null || key == null || key.isEmpty()) return null;
            for (int i = 0; i < legacy.length(); i++) {
                JSONObject item = legacy.optJSONObject(i);
                if (item != null && key.equals(item.optString("key", ""))) {
                    return item.optString("current_value", item.optString("default_value", ""));
                }
            }
            return null;
        }

        private boolean conditionsMatch(JSONArray conditions, JSONArray legacy) {
            if (conditions == null) return true;
            for (int i = 0; i < conditions.length(); i++) {
                JSONObject condition = conditions.optJSONObject(i);
                if (condition == null) continue;
                String actual = legacyConfigValue(legacy, condition.optString("key", ""));
                String expected = condition.optString("value", "");
                String op = condition.optString("op", "equals");
                boolean truthy = actual != null && !actual.isEmpty()
                        && !"false".equalsIgnoreCase(actual) && !"0".equals(actual);
                boolean pass;
                if ("truthy".equals(op)) pass = truthy;
                else if ("falsy".equals(op)) pass = !truthy;
                else if ("not_equals".equals(op)) pass = actual == null || !actual.equals(expected);
                else if ("contains".equals(op)) pass = actual != null && actual.contains(expected);
                else pass = actual != null && actual.equals(expected);
                if (!pass) return false;
            }
            return true;
        }

        private JSONObject makeConfigRow(int type, String key, String label,
                                          String value, JSONObject source) {
            try {
                JSONObject result = new JSONObject();
                result.put("type", type);
                result.put("key", key == null ? "" : key);
                result.put("display_name", label == null ? "Setting" : label);
                result.put("current_value", value == null ? "" : value);
                result.put("default_value", source == null ? "" : source.optString("default_value", ""));
                result.put("min_value", source == null ? "" : source.optString("min_value", ""));
                result.put("max_value", source == null ? "" : source.optString("max_value", ""));
                result.put("step", source == null ? "" : source.optString("step", ""));
                result.put("description", source == null ? "" : source.optString("description", ""));
                result.put("placeholder", source == null ? "" : source.optString("placeholder", ""));
                result.put("action_value", source == null ? "true" : source.optString("action_value", "true"));
                result.put("multiline", source != null
                        && "multiline_text".equals(source.optString("type", "")));
                result.put("disabled", source != null && source.optBoolean("disabled", false));
                if (source != null && source.has("options")) result.put("options", source.optJSONArray("options"));
                return result;
            } catch (Exception ignored) {
                return null;
            }
        }

        private JSONArray configRows(JSONObject module) {
            JSONArray legacy = module == null ? null : module.optJSONArray("configs");
            String moduleId = module == null ? "" : module.optString("module_id", "");
            if (moduleId.isEmpty()) return legacy == null ? new JSONArray() : legacy;
            String rawSchema = ExternalModBridge.getExternalModConfigSchema(moduleId);
            if (rawSchema == null || rawSchema.isEmpty()) {
                return legacy == null ? new JSONArray() : legacy;
            }
            try {
                JSONArray nodes = new JSONObject(rawSchema).optJSONArray("nodes");
                if (nodes == null || nodes.length() == 0) return legacy == null ? new JSONArray() : legacy;
                JSONArray rows = new JSONArray();
                for (int i = 0; i < nodes.length(); i++) {
                    JSONObject node = nodes.optJSONObject(i);
                    if (node == null || !conditionsMatch(node.optJSONArray("visible_when"), legacy)) continue;
                    String control = node.optString("type", "");
                    String title = node.optString("title", node.optString("key", "Setting"));
                    if ("section".equals(control) || "info".equals(control)) {
                        JSONObject item = makeConfigRow("section".equals(control) ? 8 : 9,
                                "", title, "", node);
                        if (item != null) rows.put(item);
                        continue;
                    }
                    if ("toggle_group".equals(control) || "multi_choice".equals(control)) {
                        JSONObject group = makeConfigRow(8, "", title, "", node);
                        if (group != null) rows.put(group);
                        JSONArray options = node.optJSONArray("options");
                        if (options == null) continue;
                        for (int j = 0; j < options.length(); j++) {
                            JSONObject option = options.optJSONObject(j);
                            if (option == null || option.optBoolean("disabled", false)) continue;
                            String optionKey = option.optString("key", option.optString("value", ""));
                            if (optionKey.isEmpty()) continue;
                            String current = legacyConfigValue(legacy, optionKey);
                            if (current == null || current.isEmpty()) current = option.optString("current_value", "false");
                            JSONObject toggle = makeConfigRow(0, optionKey,
                                    option.optString("label", optionKey), current, option);
                            if (toggle != null) rows.put(toggle);
                        }
                        continue;
                    }
                    int type;
                    if ("toggle".equals(control)) type = 0;
                    else if ("slider_int".equals(control)) type = 1;
                    else if ("slider_float".equals(control)) type = 2;
                    else if ("choice".equals(control)) type = 3;
                    else if ("color".equals(control)) type = 4;
                    else if ("keybind".equals(control)) type = 5;
                    else if ("text".equals(control) || "multiline_text".equals(control)) type = 6;
                    else if ("button".equals(control)) type = 7;
                    else type = 6;
                    String key = node.optString("key", node.optString("id", ""));
                    if (key.isEmpty()) continue;
                    String current = legacyConfigValue(legacy, key);
                    if (current == null || current.isEmpty()) {
                        current = node.optString("current_value", node.optString("default_value", ""));
                    }
                    JSONObject item = makeConfigRow(type, key, title, current, node);
                    if (item != null) rows.put(item);
                }
                return rows.length() == 0 && legacy != null ? legacy : rows;
            } catch (Exception ignored) {
                return legacy == null ? new JSONArray() : legacy;
            }
        }

        private String displayConfigValue(JSONObject config, String value) {
            JSONArray options = config.optJSONArray("options");
            if (options != null) {
                for (int i = 0; i < options.length(); i++) {
                    JSONObject option = options.optJSONObject(i);
                    if (option != null && value.equals(option.optString("value", ""))) {
                        return option.optString("label", value);
                    }
                }
            }
            return value;
        }

        private void drawConfigScreen(Canvas canvas) {
            JSONObject module = findModule(selectedModuleId);
            if (module == null) {
                selectedModuleId = null;
                return;
            }
            text(canvas, "‹  MODULES", dp(16), dp(34), dp(11), 0xFF4356A8, true);
            text(canvas, selectedModuleName == null ? "Settings" : selectedModuleName,
                    dp(16), dp(65), dp(16), 0xFF22283A, true);
            JSONArray configs = configRows(module);
            int count = configs.length();
            int visible = Math.max(1, (getHeight() - dp(116)) / dp(53));
            int maxScroll = Math.max(0, count - visible);
            configScrollOffset = Math.max(0, Math.min(configScrollOffset, maxScroll));
            if (count == 0) {
                text(canvas, "This module has no exposed settings.", dp(16), dp(112),
                        dp(9), 0xFF777F91, false);
                return;
            }
            for (int slot = 0; slot < visible; slot++) {
                int index = configScrollOffset + slot;
                if (index >= count) break;
                JSONObject config = configs.optJSONObject(index);
                if (config == null) continue;
                float top = dp(88) + slot * dp(53);
                int type = config.optInt("type", -1);
                String label = config.optString("display_name", config.optString("key", "Setting"));
                if (type == 8) {
                    text(canvas, label, dp(18), top + dp(24), dp(10), 0xFF4356A8, true);
                    paint.setColor(0xFFE4E7EF);
                    canvas.drawRect(dp(18), top + dp(34), getWidth() - dp(18), top + dp(35), paint);
                    continue;
                }
                row.set(dp(14), top, getWidth() - dp(14), top + dp(48));
                paint.setColor(type == 9 ? 0xFFF0F2F8 : 0xFFF5F6FA);
                canvas.drawRoundRect(row, dp(9), dp(9), paint);
                text(canvas, label, row.left + dp(10), row.top + dp(18),
                        dp(10), 0xFF22283A, true);
                String value = config.optString("current_value", config.optString("default_value", ""));
                if (type == 9) {
                    String description = config.optString("description", "");
                    text(canvas, description, row.left + dp(10), row.top + dp(35),
                            dp(8), 0xFF777F91, false);
                    continue;
                }
                value = displayConfigValue(config, value);

                if (type == 0) {
                    boolean active = "true".equalsIgnoreCase(value);
                    float cx = row.right - dp(24), cy = row.centerY() + dp(4);
                    paint.setColor(active ? 0xFF5669C5 : 0xFFD2D6E0);
                    canvas.drawRoundRect(new RectF(cx - dp(15), cy - dp(8), cx + dp(15), cy + dp(8)),
                            dp(9), dp(9), paint);
                    paint.setColor(Color.WHITE);
                    canvas.drawCircle(active ? cx + dp(6) : cx - dp(6), cy, dp(5), paint);
                } else if (type == 1 || type == 2) {
                    text(canvas, value, row.right - dp(10), row.top + dp(18),
                            dp(8), 0xFF5669C5, true);
                    try {
                        float min = Float.parseFloat(config.optString("min_value", "0"));
                        float max = Float.parseFloat(config.optString("max_value", "100"));
                        float current = Float.parseFloat(value);
                        float fraction = max <= min ? 0f : Math.max(0f, Math.min(1f, (current - min) / (max - min)));
                        float left = row.left + dp(10), right = row.right - dp(10);
                        float y = row.bottom - dp(10);
                        paint.setColor(0xFFD2D6E0);
                        canvas.drawRoundRect(left, y, right, y + dp(3), dp(2), dp(2), paint);
                        paint.setColor(0xFF5669C5);
                        canvas.drawRoundRect(left, y, left + (right - left) * fraction,
                                y + dp(3), dp(2), dp(2), paint);
                    } catch (NumberFormatException ignored) {}
                } else {
                    text(canvas, value.isEmpty() ? "Tap to change" : value,
                            row.right - dp(10), row.top + dp(36), dp(8), 0xFF5669C5, false);
                }
            }
            if (count > visible) {
                float top = dp(88), bottom = top + visible * dp(53) - dp(5);
                float thumbHeight = Math.max(dp(22), (bottom - top) * visible / count);
                float thumbTop = top + (bottom - top - thumbHeight) * configScrollOffset / Math.max(1f, maxScroll);
                paint.setColor(0xFF5669C5);
                canvas.drawRoundRect(getWidth() - dp(5), thumbTop,
                        getWidth() - dp(2), thumbTop + thumbHeight, dp(2), dp(2), paint);
            }
        }

        private void changeConfig(JSONObject config, float touchX) {
            if (config == null || selectedModuleId == null || config.optBoolean("disabled", false)) return;
            String key = config.optString("key", "");
            int type = config.optInt("type", -1);
            if (key.isEmpty() || type == 8 || type == 9) return;
            String value = config.optString("current_value", config.optString("default_value", ""));
            String next = value;
            if (type == 0) {
                next = "true".equalsIgnoreCase(value) ? "false" : "true";
            } else if (type == 1 || type == 2) {
                try {
                    float min = Float.parseFloat(config.optString("min_value", "0"));
                    float max = Float.parseFloat(config.optString("max_value", "100"));
                    float fraction = Math.max(0f, Math.min(1f,
                            (touchX - dp(24)) / Math.max(1f, getWidth() - dp(48))));
                    float selected = min + (max - min) * fraction;
                    float step = Float.parseFloat(config.optString("step", "0"));
                    if (step > 0f) selected = min + Math.round((selected - min) / step) * step;
                    selected = Math.max(min, Math.min(max, selected));
                    next = type == 1 ? Integer.toString(Math.round(selected))
                            : Float.toString(selected);
                } catch (NumberFormatException ignored) { return; }
            } else if (type == 3) {
                java.util.ArrayList<String> options = new java.util.ArrayList<>();
                JSONArray configuredOptions = config.optJSONArray("options");
                if (configuredOptions != null) {
                    for (int i = 0; i < configuredOptions.length(); i++) {
                        JSONObject option = configuredOptions.optJSONObject(i);
                        if (option != null && !option.optBoolean("disabled", false)) {
                            String optionValue = option.optString("value", "");
                            if (!optionValue.isEmpty()) options.add(optionValue);
                        }
                    }
                } else {
                    String first = config.optString("default_value", "");
                    if (!first.isEmpty()) options.add(first);
                    String rest = config.optString("min_value", "");
                    for (String option : rest.split(",")) if (!option.isEmpty()) options.add(option.trim());
                }
                if (options.isEmpty()) return;
                int index = options.indexOf(value);
                next = options.get((index + 1 + options.size()) % options.size());
            } else if (type == 4) {
                String[] colors = {"#FFFFFF", "#FF5555", "#55FF55", "#5555FF",
                        "#FFFF55", "#55FFFF", "#FF55FF", "#222222"};
                int index = -1;
                for (int i = 0; i < colors.length; i++) if (colors[i].equalsIgnoreCase(value)) index = i;
                next = colors[(index + 1 + colors.length) % colors.length];
            } else if (type == 5) {
                int[] keys = {0, 51, 29, 47, 32, 62, 59, 60, 113, 57, 19, 20, 21, 22};
                int current;
                try { current = Integer.parseInt(value); } catch (NumberFormatException e) { current = 0; }
                int index = 0;
                for (int i = 0; i < keys.length; i++) if (keys[i] == current) index = i;
                next = Integer.toString(keys[(index + 1) % keys.length]);
            } else if (type == 6) {
                editTextConfig(config, key, value);
                return;
            } else if (type == 7) {
                next = config.optString("action_value", "true");
            } else {
                return;
            }
            ExternalModBridge.setExternalModConfig(selectedModuleId, key, next);
            invalidate();
            if (hudView != null) hudView.invalidate();
        }

        private void editTextConfig(JSONObject config, String key, String currentValue) {
            EditText editor = new EditText(activity);
            boolean multiline = config.optBoolean("multiline", false);
            editor.setSingleLine(!multiline);
            if (multiline) {
                editor.setMinLines(3);
                editor.setGravity(android.view.Gravity.TOP | android.view.Gravity.START);
                editor.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                        | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                        | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            }
            String placeholder = config.optString("placeholder", "");
            if (!placeholder.isEmpty()) editor.setHint(placeholder);
            editor.setText(currentValue);
            editor.setSelection(editor.length());
            new AlertDialog.Builder(activity)
                    .setTitle(config.optString("display_name", key))
                    .setView(editor)
                    .setPositiveButton("Save", (dialog, which) -> {
                        ExternalModBridge.setExternalModConfig(
                                selectedModuleId, key, editor.getText().toString());
                        invalidate();
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
        }

        private void drawModuleRow(Canvas canvas, JSONObject module, float top) {
            String name = module.optString("display_name", "Module");
            String description = module.optString("description", "");
            boolean isEnabled = module.optBoolean("enabled", false);
            row.set(dp(14), top, getWidth() - dp(14), top + dp(48));
            paint.setColor(0xFFF5F6FA);
            canvas.drawRoundRect(row, dp(9), dp(9), paint);
            canvas.save();
            canvas.clipRect(row.left + dp(9), row.top, row.right - dp(58), row.bottom);
            text(canvas, name, row.left + dp(10), row.top + dp(19), dp(11), 0xFF22283A, true);
            text(canvas, "›", row.right - dp(55), row.top + dp(31), dp(16), 0xFF5669C5, true);
            String shortDescription = description.length() > 42
                    ? description.substring(0, 39) + "..." : description;
            text(canvas, shortDescription, row.left + dp(10), row.top + dp(36),
                    dp(8), 0xFF777F91, false);
            canvas.restore();
            float cx = row.right - dp(25), cy = row.centerY();
            paint.setColor(isEnabled ? 0xFF5669C5 : 0xFFD2D6E0);
            canvas.drawRoundRect(new RectF(cx - dp(15), cy - dp(9), cx + dp(15), cy + dp(9)),
                    dp(10), dp(10), paint);
            paint.setColor(Color.WHITE);
            canvas.drawCircle(isEnabled ? cx + dp(6) : cx - dp(6), cy, dp(6), paint);
        }
        private void text(Canvas c, String value, float x, float y, float size, int color, boolean bold) {
            paint.setColor(color); paint.setTextSize(size);
            paint.setTypeface(bold ? android.graphics.Typeface.DEFAULT_BOLD : android.graphics.Typeface.DEFAULT);
            paint.setTextAlign(Paint.Align.LEFT); c.drawText(value, x, y, paint);
        }
        private void drawRow(Canvas c, String title, String subtitle, String key, boolean fallback, float top) {
            row.set(dp(16), top, getWidth() - dp(16), top + dp(54));
            paint.setColor(0xFFF5F6FA); c.drawRoundRect(row, dp(10), dp(10), paint);
            text(c, title, row.left + dp(12), row.top + dp(22), dp(12), 0xFF22283A, true);
            text(c, subtitle, row.left + dp(12), row.top + dp(40), dp(9), 0xFF777F91, false);
            float cx = row.right - dp(24), cy = row.centerY();
            paint.setColor(enabled(key, fallback) ? 0xFF5669C5 : 0xFFD2D6E0);
            c.drawRoundRect(new RectF(cx - dp(15), cy - dp(9), cx + dp(15), cy + dp(9)),
                    dp(10), dp(10), paint);
            paint.setColor(Color.WHITE);
            c.drawCircle(enabled(key, fallback) ? cx + dp(6) : cx - dp(6), cy, dp(6), paint);
        }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            paint.setColor(Color.WHITE);
            canvas.drawRoundRect(new RectF(0, 0, getWidth(), getHeight()), dp(18), dp(18), paint);
            paint.setColor(0xFF4356A8);
            canvas.drawRoundRect(new RectF(0, 0, getWidth(), dp(7)), dp(5), dp(5), paint);
            if (selectedModuleId != null) {
                drawConfigScreen(canvas);
                text(canvas, "Tap a setting to change it  ·  ‹ to return",
                        dp(14), getHeight() - dp(15), dp(8), 0xFF7B8292, false);
                return;
            }
            text(canvas, "✦  ASTRYX", dp(18), dp(38), dp(19), 0xFF22283A, true);
            text(canvas, "NATIVE MODULES  ·  by Afterdarkz1", dp(18), dp(58), dp(9), 0xFF7B8292, false);
            JSONArray items = modules();
            int count = items.length();
            int visible = Math.max(1, (getHeight() - dp(116)) / dp(53));
            int maxScroll = Math.max(0, count - visible);
            scrollOffset = Math.max(0, Math.min(scrollOffset, maxScroll));
            String status = count > 0 ? (count + " modules detected")
                    : (nativeReady ? "Waiting for Minecraft render hooks" : "Native module bridge unavailable");
            text(canvas, status, dp(18), dp(84), dp(9),
                    nativeReady ? 0xFF4356A8 : 0xFF8A6B2A, true);
            if (count == 0) {
                text(canvas, "No native modules registered yet.", dp(18), dp(128),
                        dp(10), 0xFF777F91, false);
            } else {
                for (int slot = 0; slot < visible; slot++) {
                    int index = scrollOffset + slot;
                    if (index >= count) break;
                    JSONObject module = items.optJSONObject(index);
                    if (module != null) drawModuleRow(canvas, module, dp(96) + slot * dp(53));
                }
                if (count > visible) {
                    float trackTop = dp(96), trackBottom = trackTop + visible * dp(53) - dp(5);
                    float trackX = getWidth() - dp(5);
                    paint.setColor(0xFFE6E9F1);
                    canvas.drawRoundRect(trackX, trackTop, trackX + dp(2), trackBottom, dp(2), dp(2), paint);
                    float thumbHeight = Math.max(dp(22), (trackBottom - trackTop) * visible / count);
                    float thumbTop = trackTop + (trackBottom - trackTop - thumbHeight)
                            * scrollOffset / Math.max(1f, maxScroll);
                    paint.setColor(0xFF5669C5);
                    canvas.drawRoundRect(trackX - dp(1), thumbTop, trackX + dp(3),
                            thumbTop + thumbHeight, dp(2), dp(2), paint);
                }
            }
            text(canvas, "Tap a module to enable or disable  ·  swipe to scroll",
                    dp(14), getHeight() - dp(15), dp(8), 0xFF7B8292, false);
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                touchStartY = event.getY();
                touchStartScroll = selectedModuleId != null ? configScrollOffset : scrollOffset;
                dragged = false;
                return true;
            }
            if (event.getAction() == MotionEvent.ACTION_MOVE) {
                float delta = touchStartY - event.getY();
                if (Math.abs(delta) > dp(7)) dragged = true;
                if (dragged) {
                    int pitch = Math.max(1, dp(53));
                    if (selectedModuleId != null) {
                        JSONObject module = findModule(selectedModuleId);
                        JSONArray configs = module == null ? new JSONArray() : configRows(module);
                        int count = configs.length();
                        int visible = Math.max(1, (getHeight() - dp(116)) / dp(53));
                        configScrollOffset = Math.max(0, Math.min(Math.max(0, count - visible),
                                touchStartScroll + Math.round(delta / pitch)));
                    } else {
                        JSONArray items = modules();
                        int visible = Math.max(1, (getHeight() - dp(116)) / dp(53));
                        scrollOffset = Math.max(0, Math.min(Math.max(0, items.length() - visible),
                                touchStartScroll + Math.round(delta / pitch)));
                    }
                    invalidate();
                }
                return true;
            }
            if (event.getAction() != MotionEvent.ACTION_UP) return true;
            if (dragged) return true;
            float y = event.getY();
            if (selectedModuleId != null) {
                if (y < dp(70) && event.getX() < dp(100)) {
                    selectedModuleId = null;
                    selectedModuleName = null;
                    configScrollOffset = 0;
                    invalidate();
                    return true;
                }
                if (y >= dp(88)) {
                    int slot = (int) ((y - dp(88)) / dp(53));
                    JSONObject module = findModule(selectedModuleId);
                    JSONArray configs = module == null ? new JSONArray() : configRows(module);
                    int index = configScrollOffset + slot;
                    if (slot >= 0 && index < configs.length()) {
                        JSONObject config = configs.optJSONObject(index);
                        if (config != null) changeConfig(config, event.getX());
                    }
                }
                return true;
            }
            if (y < dp(52) && event.getX() > getWidth() - dp(54)) {
                closePanel();
                return true;
            }
            if (y >= dp(96)) {
                int slot = (int) ((y - dp(96)) / dp(53));
                int index = scrollOffset + slot;
                JSONArray items = modules();
                if (slot >= 0 && index < items.length()) {
                    JSONObject module = items.optJSONObject(index);
                    if (module != null) {
                        String id = module.optString("module_id", "");
                        if (!id.isEmpty()) {
                            if (event.getX() > getWidth() - dp(62)) {
                                ExternalModBridge.toggleExternalMod(id,
                                        !module.optBoolean("enabled", false));
                            } else {
                                selectedModuleId = id;
                                selectedModuleName = module.optString("display_name", "Settings");
                                configScrollOffset = 0;
                            }
                        }
                    }
                }
            }
            invalidate();
            if (hudView != null) hudView.invalidate();
            return true;
        }
    }

    private static final class LogBridge {
        static void info(String message) { android.util.Log.i("ASTRYX", message); }
        static void error(String message, Throwable error) { android.util.Log.e("ASTRYX", message, error); }
    }
}
