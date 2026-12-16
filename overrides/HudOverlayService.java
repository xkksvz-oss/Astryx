package com.afterdarkz.astrx;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public final class HudOverlayService extends Service {
    private static final String CHANNEL_ID = "astryx_hud";
    private static final int NOTIFICATION_ID = 7314;
    private static final String PREFS = "astryx_hud";

    private static final String KEY_TIMER = "session_timer";
    private static final String KEY_BATTERY = "battery_hud";
    private static final String KEY_CLOCK = "clock_hud";
    private static final String KEY_TAG = "astryx_tag";
    private static final String KEY_COMPACT = "compact_layout";
    private static final String KEY_OPACITY = "panel_opacity";

    private static final int ITEM_TOGGLE = 1;
    private static final int ITEM_UPCOMING = 2;
    private static final int ITEM_CYCLE = 3;
    private static final int ITEM_ACTION = 4;
    private static final int ITEM_INFO = 5;

    private static final String[] TABS = {"HUD", "VISUAL", "MOVE", "APPS", "INFO"};

    private WindowManager windowManager;
    private WindowManager.LayoutParams canvasParams;
    private WindowManager.LayoutParams buttonParams;
    private WindowManager.LayoutParams panelParams;

    private HudCanvas hudCanvas;
    private FloatingButton floatingButton;
    private ControlPanel controlPanel;

    private boolean panelAdded;
    private boolean finishing;

    private boolean showTimer;
    private boolean showBattery;
    private boolean showClock;
    private boolean showTag;
    private boolean compactLayout;
    private int panelOpacity;

    private String selectedTab = "HUD";
    private int scrollOffset;
    private int panelWidthDp;
    private int panelHeightDp;

    private long sessionStartedAt;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final Runnable refreshTask = new Runnable() {
        @Override public void run() {
            if (hudCanvas != null) hudCanvas.invalidate();
            if (controlPanel != null) controlPanel.invalidate();
            if (!finishing) handler.postDelayed(this, 1000L);
        }
    };

    private static final class Item {
        final String title;
        final String subtitle;
        final int type;
        final String key;

        Item(String title, String subtitle, int type, String key) {
            this.title = title;
            this.subtitle = subtitle;
            this.type = type;
            this.key = key;
        }
    }

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        sessionStartedAt = SystemClock.elapsedRealtime();
        loadSettings();
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }

        if (intent != null && "STOP".equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }

        startForegroundCompat();

        loadSettings();
        if (hudCanvas == null) {
            attachOverlay();
        } else {
            if (hudCanvas != null) hudCanvas.invalidate();
            if (controlPanel != null) controlPanel.invalidate();
        }
        return START_STICKY;
    }

    private void startForegroundCompat() {
        Notification notification = buildNotification();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            );
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    public static void setSetting(Context context, String key, boolean enabled) {
        if (!KEY_TIMER.equals(key)
            && !KEY_BATTERY.equals(key)
            && !KEY_CLOCK.equals(key)
            && !KEY_TAG.equals(key)) return;

        context.getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putBoolean(key, enabled)
            .apply();

        refreshRunningService(context);
    }

    private static void refreshRunningService(Context context) {
        if (!Settings.canDrawOverlays(context)) return;
        Intent update = new Intent(context, HudOverlayService.class);
        update.setAction("UPDATE");
        try {
            if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(update);
            else context.startService(update);
        } catch (RuntimeException ignored) {
            // Settings stay saved and are applied the next time the HUD starts.
        }
    }

    private void loadSettings() {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        showTimer = prefs.getBoolean(KEY_TIMER, false);
        showBattery = prefs.getBoolean(KEY_BATTERY, false);
        showClock = prefs.getBoolean(KEY_CLOCK, false);
        showTag = prefs.getBoolean(KEY_TAG, true);
        compactLayout = prefs.getBoolean(KEY_COMPACT, true);
        panelOpacity = prefs.getInt(KEY_OPACITY, 94);
    }

    private void saveSettings() {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putBoolean(KEY_TIMER, showTimer)
            .putBoolean(KEY_BATTERY, showBattery)
            .putBoolean(KEY_CLOCK, showClock)
            .putBoolean(KEY_TAG, showTag)
            .putBoolean(KEY_COMPACT, compactLayout)
            .putInt(KEY_OPACITY, panelOpacity)
            .apply();

        if (hudCanvas != null) hudCanvas.invalidate();
        if (controlPanel != null) controlPanel.invalidate();
    }

    private void attachOverlay() {
        if (hudCanvas != null) return;

        hudCanvas = new HudCanvas();
        canvasParams = new WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        );
        canvasParams.gravity = Gravity.TOP | Gravity.START;
        canvasParams.alpha = 0.75f;

        try {
            windowManager.addView(hudCanvas, canvasParams);
        } catch (RuntimeException error) {
            hudCanvas = null;
            stopSelf();
            return;
        }

        floatingButton = new FloatingButton();
        int screenWidth = getResources().getDisplayMetrics().widthPixels;
        int screenHeight = getResources().getDisplayMetrics().heightPixels;
        buttonParams = new WindowManager.LayoutParams(
            dp(50),
            dp(50),
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        );
        buttonParams.gravity = Gravity.TOP | Gravity.START;
        buttonParams.x = Math.max(dp(8), screenWidth - dp(66));
        buttonParams.y = Math.max(dp(90), screenHeight - dp(190));

        try {
            windowManager.addView(floatingButton, buttonParams);
        } catch (RuntimeException error) {
            stopSelf();
            return;
        }

        handler.removeCallbacks(refreshTask);
        handler.post(refreshTask);

        // Open the complete ClickGUI as soon as the overlay starts.
        openPanel();
    }

    private int overlayWindowType() {
        return Build.VERSION.SDK_INT >= 26
            ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            : WindowManager.LayoutParams.TYPE_PHONE;
    }

    private void openPanel() {
        if (panelAdded || finishing) return;

        controlPanel = new ControlPanel();
        float density = getResources().getDisplayMetrics().density;
        int screenWidthDp = (int) (getResources().getDisplayMetrics().widthPixels / density);
        int screenHeightDp = (int) (getResources().getDisplayMetrics().heightPixels / density);

        // Compact, mobile-first ClickGUI dimensions (approximately 300 x 400 dp).
        panelWidthDp = Math.max(260, Math.min(310, screenWidthDp - 24));
        panelHeightDp = Math.max(320, Math.min(420, screenHeightDp - 80));

        panelParams = new WindowManager.LayoutParams(
            dp(panelWidthDp),
            dp(panelHeightDp),
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        );
        panelParams.gravity = Gravity.TOP | Gravity.START;
        panelParams.x = Math.max(dp(8), dp((screenWidthDp - panelWidthDp) / 2));
        panelParams.y = Math.max(dp(12), dp((screenHeightDp - panelHeightDp) / 2));

        try {
            windowManager.addView(controlPanel, panelParams);
            panelAdded = true;
        } catch (RuntimeException error) {
            controlPanel = null;
            panelAdded = false;
        }
    }

    private void closePanel() {
        if (!panelAdded || controlPanel == null) return;
        try {
            windowManager.removeView(controlPanel);
        } catch (RuntimeException ignored) {
        }
        controlPanel = null;
        panelAdded = false;
    }

    private void recenterPanel() {
        if (panelParams == null || controlPanel == null) return;
        float density = getResources().getDisplayMetrics().density;
        int widthDp = (int) (getResources().getDisplayMetrics().widthPixels / density);
        int heightDp = (int) (getResources().getDisplayMetrics().heightPixels / density);
        panelParams.x = dp(Math.max(8, (widthDp - panelWidthDp) / 2));
        panelParams.y = dp(Math.max(12, (heightDp - panelHeightDp) / 2));
        try { windowManager.updateViewLayout(controlPanel, panelParams); }
        catch (RuntimeException ignored) {}
    }

    private void resetFloatingButtonPosition() {
        if (buttonParams == null || floatingButton == null) return;
        int width = getResources().getDisplayMetrics().widthPixels;
        int height = getResources().getDisplayMetrics().heightPixels;
        buttonParams.x = Math.max(dp(8), width - dp(66));
        buttonParams.y = Math.max(dp(90), height - dp(190));
        try { windowManager.updateViewLayout(floatingButton, buttonParams); }
        catch (RuntimeException ignored) {}
    }

    private void stopOverlay() {
        stopSelf();
    }

    private String elapsedText() {
        long seconds = Math.max(0L, (SystemClock.elapsedRealtime() - sessionStartedAt) / 1000L);
        long hours = seconds / 3600L;
        long minutes = (seconds % 3600L) / 60L;
        long remainder = seconds % 60L;
        if (hours > 0L) {
            return String.format(Locale.ROOT, "%02d:%02d:%02d", hours, minutes, remainder);
        }
        return String.format(Locale.ROOT, "%02d:%02d", minutes, remainder);
    }

    private String batteryText() {
        try {
            Intent battery = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (battery == null) return "Batería --";
            int level = battery.getIntExtra("level", -1);
            int scale = battery.getIntExtra("scale", 100);
            if (level < 0 || scale <= 0) return "Batería --";
            return "Batería " + Math.round(level * 100f / scale) + "%";
        } catch (RuntimeException error) {
            return "Batería --";
        }
    }

    private String clockText() {
        return new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationChannel channel = new NotificationChannel(
            CHANNEL_ID, "ASTRYX HUD", NotificationManager.IMPORTANCE_LOW
        );
        channel.setDescription("Mantiene activo el ClickGUI y HUD visual de ASTRYX.");
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager != null) manager.createNotificationChannel(channel);
    }

    private Notification buildNotification() {
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(this, CHANNEL_ID)
            : new Notification.Builder(this);
        return builder
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("ASTRYX ClickGUI activo")
            .setContentText("Panel de módulos y elementos visuales sobre Minecraft.")
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .build();
    }

    @Override
    public void onDestroy() {
        finishing = true;
        handler.removeCallbacksAndMessages(null);
        closePanel();

        if (floatingButton != null) {
            try { windowManager.removeView(floatingButton); } catch (RuntimeException ignored) {}
            floatingButton = null;
        }
        if (hudCanvas != null) {
            try { windowManager.removeView(hudCanvas); } catch (RuntimeException ignored) {}
            hudCanvas = null;
        }
        stopForeground(true);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void saveHudProfile() {
        SharedPreferences current = getSharedPreferences(PREFS, MODE_PRIVATE);
        SharedPreferences.Editor profile = getSharedPreferences("astryx_hud_profile", MODE_PRIVATE).edit();
        profile.putBoolean(KEY_TIMER, current.getBoolean(KEY_TIMER, false));
        profile.putBoolean(KEY_BATTERY, current.getBoolean(KEY_BATTERY, false));
        profile.putBoolean(KEY_CLOCK, current.getBoolean(KEY_CLOCK, false));
        profile.putBoolean(KEY_TAG, current.getBoolean(KEY_TAG, true));
        profile.putBoolean(KEY_COMPACT, current.getBoolean(KEY_COMPACT, true));
        profile.putInt(KEY_OPACITY, current.getInt(KEY_OPACITY, 94));
        profile.putBoolean("saved", true);
        profile.apply();
        Toast.makeText(this, "Perfil HUD guardado.", Toast.LENGTH_SHORT).show();
    }

    private void loadHudProfile() {
        SharedPreferences profile = getSharedPreferences("astryx_hud_profile", MODE_PRIVATE);
        if (!profile.getBoolean("saved", false)) {
            Toast.makeText(this, "Todavía no hay un perfil guardado.", Toast.LENGTH_SHORT).show();
            return;
        }
        SharedPreferences.Editor current = getSharedPreferences(PREFS, MODE_PRIVATE).edit();
        current.putBoolean(KEY_TIMER, profile.getBoolean(KEY_TIMER, false));
        current.putBoolean(KEY_BATTERY, profile.getBoolean(KEY_BATTERY, false));
        current.putBoolean(KEY_CLOCK, profile.getBoolean(KEY_CLOCK, false));
        current.putBoolean(KEY_TAG, profile.getBoolean(KEY_TAG, true));
        current.putBoolean(KEY_COMPACT, profile.getBoolean(KEY_COMPACT, true));
        current.putInt(KEY_OPACITY, profile.getInt(KEY_OPACITY, 94));
        current.apply();
        loadSettings();
        saveSettings();
        Toast.makeText(this, "Perfil HUD restaurado.", Toast.LENGTH_SHORT).show();
    }

    private void resetHudProfile() {
        showTimer = false;
        showBattery = false;
        showClock = false;
        showTag = true;
        compactLayout = true;
        panelOpacity = 94;
        saveSettings();
        selectedTab = "HUD";
        scrollOffset = 0;
        Toast.makeText(this, "Ajustes HUD restablecidos.", Toast.LENGTH_SHORT).show();
    }

    private int accent() {
        return Color.rgb(205, 164, 55);
    }

    private int panelBackground() {
        int alpha = Math.max(80, Math.min(99, panelOpacity)) * 255 / 100;
        return Color.argb(alpha, 249, 250, 253);
    }

    private final class HudCanvas extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float density = getResources().getDisplayMetrics().density;

        HudCanvas() {
            super(HudOverlayService.this);
            setLayerType(View.LAYER_TYPE_HARDWARE, null);
        }

        private void drawPill(Canvas canvas, String text, float left, float top, int accentColor) {
            paint.setTypeface(android.graphics.Typeface.create(
                "sans-serif-medium", android.graphics.Typeface.BOLD
            ));
            paint.setTextSize(11f);
            float textWidth = paint.measureText(text);
            RectF pill = new RectF(left, top, left + textWidth + 20f, top + 27f);
            paint.setColor(0xD91B2230);
            canvas.drawRoundRect(pill, 9f, 9f, paint);
            paint.setColor(accentColor);
            canvas.drawCircle(left + 9f, top + 13.5f, 2.5f, paint);
            paint.setColor(Color.WHITE);
            canvas.drawText(text, left + 16f, top + 18f, paint);
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            canvas.save();
            canvas.scale(density, density);

            float y = 24f;
            if (showTag) {
                drawPill(canvas, "ASTRYX", 14f, y, accent());
                y += 33f;
            }
            if (showTimer) {
                drawPill(canvas, elapsedText(), 14f, y, accent());
                y += 33f;
            }
            if (showBattery) {
                drawPill(canvas, batteryText(), 14f, y, accent());
                y += 33f;
            }
            if (showClock) {
                drawPill(canvas, clockText(), 14f, y, accent());
            }

            canvas.restore();
        }
    }

    private final class FloatingButton extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float downRawX;
        private float downRawY;
        private int startX;
        private int startY;
        private boolean dragged;

        FloatingButton() {
            super(HudOverlayService.this);
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float d = getResources().getDisplayMetrics().density;
            canvas.save();
            canvas.scale(d, d);
            float size = getWidth() / d;

            paint.setColor(0xF7FFFFFF);
            canvas.drawCircle(size / 2f, size / 2f, size / 2f - 1f, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1f);
            paint.setColor(0x99FFFFFF);
            canvas.drawCircle(size / 2f, size / 2f, size / 2f - 1f, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(accent());
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(25f);
            paint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            canvas.drawText("✦", size / 2f, size / 2f + 8f, paint);
            canvas.restore();
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            if (buttonParams == null) return false;
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    downRawX = event.getRawX();
                    downRawY = event.getRawY();
                    startX = buttonParams.x;
                    startY = buttonParams.y;
                    dragged = false;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = event.getRawX() - downRawX;
                    float dy = event.getRawY() - downRawY;
                    if (Math.abs(dx) + Math.abs(dy) > dp(7)) dragged = true;
                    if (dragged) {
                        buttonParams.x = startX + (int) dx;
                        buttonParams.y = startY + (int) dy;
                        try { windowManager.updateViewLayout(this, buttonParams); }
                        catch (RuntimeException ignored) {}
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    if (!dragged) {
                        if (panelAdded) closePanel();
                        else openPanel();
                    }
                    performClick();
                    return true;
            }
            return true;
        }

        @Override public boolean performClick() {
            super.performClick();
            return true;
        }
    }

    private final class ControlPanel extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float density = getResources().getDisplayMetrics().density;

        private float downRawX;
        private float downRawY;
        private float downLocalY;
        private float downLocalX;
        private int startX;
        private int startY;
        private int startScroll;
        private boolean moved;
        private boolean movingPanel;
        private boolean scrolling;

        ControlPanel() {
            super(HudOverlayService.this);
            setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        }

        private float widthDp() {
            return getWidth() / density;
        }

        private float heightDp() {
            return getHeight() / density;
        }

        private float contentTop() {
            return 116f;
        }

        private float contentBottom() {
            return heightDp() - 34f;
        }

        private float rowHeight() {
            return compactLayout ? 50f : 57f;
        }

        private List<Item> itemsForTab() {
            List<Item> items = new ArrayList<>();

            if ("HUD".equals(selectedTab)) {
                items.add(new Item("Session Timer", "Tiempo desde que activaste ASTRYX", ITEM_TOGGLE, KEY_TIMER));
                items.add(new Item("Battery HUD", "Porcentaje real de batería del teléfono", ITEM_TOGGLE, KEY_BATTERY));
                items.add(new Item("Clock", "Hora local en pantalla", ITEM_TOGGLE, KEY_CLOCK));
                items.add(new Item("ASTRYX Tag", "Identificador visual del cliente", ITEM_TOGGLE, KEY_TAG));
                items.add(new Item("FPS Counter", "Requiere integración nativa con Bedrock", ITEM_UPCOMING, null));
                items.add(new Item("CPS Counter", "Requiere eventos de entrada del juego", ITEM_UPCOMING, null));
                items.add(new Item("Armor HUD", "Requiere acceso autorizado al inventario", ITEM_UPCOMING, null));
                items.add(new Item("Keystrokes", "Requiere eventos de controles de Bedrock", ITEM_UPCOMING, null));
                items.add(new Item("Item Counter", "Requiere datos de inventario de Bedrock", ITEM_UPCOMING, null));
                items.add(new Item("Tab List", "Requiere fuente autorizada de jugadores", ITEM_UPCOMING, null));
            } else if ("VISUAL".equals(selectedTab)) {
                items.add(new Item("Compact Layout", "Diseño compacto para móvil", ITEM_TOGGLE, KEY_COMPACT));
                items.add(new Item("Panel Opacity", "Toca para cambiar la transparencia", ITEM_CYCLE, KEY_OPACITY));
                items.add(new Item("Block Outline", "Necesita integración con el renderizador", ITEM_UPCOMING, null));
                items.add(new Item("Glint Editor", "Necesita compatibilidad con recursos del juego", ITEM_UPCOMING, null));
                items.add(new Item("Motion Blur", "No disponible en la capa externa", ITEM_UPCOMING, null));
            } else if ("MOVE".equals(selectedTab)) {
                items.add(new Item("Recenter ClickGUI", "Centrar nuevamente la ventana ASTRYX", ITEM_ACTION, "recenter"));
                items.add(new Item("Reset Floating Button", "Mover el botón ✦ a la esquina inferior derecha", ITEM_ACTION, "reset_button"));
                items.add(new Item("Zoom", "Requiere integración con los controles de Bedrock", ITEM_UPCOMING, null));
                items.add(new Item("Freelook", "Requiere integración con la cámara de Bedrock", ITEM_UPCOMING, null));
                items.add(new Item("Auto Sprint", "No está disponible desde la ventana superpuesta", ITEM_UPCOMING, null));
                items.add(new Item("Movement Controls", "Los controles táctiles del juego no se interceptan", ITEM_INFO, null));
            } else if ("APPS".equals(selectedTab)) {
                items.add(new Item("Save HUD Profile", "Guardar widgets y preferencias actuales", ITEM_ACTION, "save_profile"));
                items.add(new Item("Load HUD Profile", "Restaurar tu perfil guardado", ITEM_ACTION, "load_profile"));
                items.add(new Item("Reset HUD Settings", "Restablecer los ajustes visuales", ITEM_ACTION, "reset_profile"));
                items.add(new Item("Open ASTRYX Launcher", "Volver a la aplicación de configuración", ITEM_ACTION, "launch"));
                items.add(new Item("Close ClickGUI", "Ocultar el panel; el botón ✦ seguirá disponible", ITEM_ACTION, "close"));
                items.add(new Item("Stop HUD", "Detener por completo la superposición", ITEM_ACTION, "stop"));
            } else {
                items.add(new Item("ASTRYX", "Cliente visual para Minecraft Bedrock Android", ITEM_INFO, null));
                items.add(new Item("made Afterdarkz1", "Creador", ITEM_INFO, null));
                items.add(new Item("@afterdarkz11", "TikTok", ITEM_INFO, null));
                items.add(new Item("Overlay Version", "0.2.0 · Android", ITEM_INFO, null));
                items.add(new Item("Game Integration", "HUD externo; sin lectura de memoria del juego", ITEM_INFO, null));
            }
            return items;
        }

        private boolean itemEnabled(String key) {
            if (KEY_TIMER.equals(key)) return showTimer;
            if (KEY_BATTERY.equals(key)) return showBattery;
            if (KEY_CLOCK.equals(key)) return showClock;
            if (KEY_TAG.equals(key)) return showTag;
            if (KEY_COMPACT.equals(key)) return compactLayout;
            return false;
        }

        private void drawText(Canvas canvas, String value, float x, float y, float size,
                              int color, boolean bold, Paint.Align align) {
            paint.setColor(color);
            paint.setTextSize(size);
            paint.setTextAlign(align);
            paint.setTypeface(android.graphics.Typeface.create(
                "sans-serif", bold ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL
            ));
            paint.clearShadowLayer();
            canvas.drawText(value, x, y, paint);
        }

        private int colorText() {
            return Color.rgb(39, 45, 57);
        }

        private int colorMuted() {
            return Color.rgb(125, 133, 147);
        }

        private void drawToggle(Canvas canvas, float x, float centerY, boolean enabled) {
            float right = widthDp() - 17f;
            RectF chip = new RectF(right - 47f, centerY - 11f, right, centerY + 11f);
            paint.setColor(enabled ? accent() : 0xFFD9DEE8);
            canvas.drawRoundRect(chip, 11f, 11f, paint);
            drawText(canvas, enabled ? "ON" : "OFF", chip.centerX(), centerY + 3.5f,
                9f, Color.WHITE, true, Paint.Align.CENTER);
            paint.setTextAlign(Paint.Align.LEFT);
        }

        private void drawItem(Canvas canvas, Item item, float top, int index) {
            float h = rowHeight();
            float left = 10f;
            float right = widthDp() - 10f;
            RectF row = new RectF(left, top + 3f, right, top + h - 3f);

            int bg = index % 2 == 0 ? 0xFFFFFFFF : 0xFFF7F8FB;
            paint.setColor(bg);
            canvas.drawRoundRect(row, 12f, 12f, paint);

            drawText(canvas, item.title, 20f, top + h * 0.43f, 12f,
                colorText(), true, Paint.Align.LEFT);
            drawText(canvas, item.subtitle, 20f, top + h * 0.70f, 9f,
                colorMuted(), false, Paint.Align.LEFT);

            if (item.type == ITEM_TOGGLE) {
                drawToggle(canvas, 0f, top + h / 2f, itemEnabled(item.key));
            } else if (item.type == ITEM_UPCOMING) {
                RectF chip = new RectF(widthDp() - 70f, top + h / 2f - 10f,
                    widthDp() - 18f, top + h / 2f + 10f);
                paint.setColor(0xFFE9ECF2);
                canvas.drawRoundRect(chip, 9f, 9f, paint);
                drawText(canvas, "PEND.", chip.centerX(), chip.centerY() + 3f,
                    8f, colorMuted(), true, Paint.Align.CENTER);
            } else if (item.type == ITEM_CYCLE) {
                String value = panelOpacity + "%";
                RectF chip = new RectF(widthDp() - 67f, top + h / 2f - 11f,
                    widthDp() - 18f, top + h / 2f + 11f);
                paint.setColor(accent());
                canvas.drawRoundRect(chip, 10f, 10f, paint);
                drawText(canvas, value, chip.centerX(), chip.centerY() + 3.5f,
                    9f, Color.WHITE, true, Paint.Align.CENTER);
            } else if (item.type == ITEM_ACTION) {
                drawText(canvas, "›", widthDp() - 25f, top + h / 2f + 5f,
                    20f, accent(), true, Paint.Align.CENTER);
            } else if (item.type == ITEM_INFO) {
                paint.setColor(accent());
                canvas.drawCircle(widthDp() - 25f, top + h / 2f, 3f, paint);
            }
        }

        private void drawTabs(Canvas canvas) {
            float width = widthDp();
            float tabWidth = (width - 20f) / TABS.length;
            for (int i = 0; i < TABS.length; i++) {
                float left = 10f + i * tabWidth;
                RectF tab = new RectF(left + 2f, 69f, left + tabWidth - 2f, 105f);
                boolean selected = TABS[i].equals(selectedTab);
                paint.setColor(selected ? 0xFFE9EDF6 : Color.TRANSPARENT);
                canvas.drawRoundRect(tab, 9f, 9f, paint);
                drawText(canvas, TABS[i], tab.centerX(), 91f, 9f,
                    selected ? accent() : colorMuted(), true, Paint.Align.CENTER);
            }
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            canvas.save();
            canvas.scale(density, density);

            float width = widthDp();
            float height = heightDp();

            paint.setColor(0x33000000);
            canvas.drawRoundRect(new RectF(2f, 4f, width - 1f, height - 1f),
                20f, 20f, paint);

            paint.setColor(panelBackground());
            canvas.drawRoundRect(new RectF(0f, 0f, width - 3f, height - 4f),
                20f, 20f, paint);

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1f);
            paint.setColor(0xFFE3E7EF);
            canvas.drawRoundRect(new RectF(0.5f, 0.5f, width - 3.5f, height - 4.5f),
                20f, 20f, paint);
            paint.setStyle(Paint.Style.FILL);

            paint.setColor(accent());
            canvas.drawRoundRect(new RectF(14f, 13f, 18f, 43f), 2f, 2f, paint);

            drawText(canvas, "✦  ASTRYX", 27f, 29f, 18f,
                colorText(), true, Paint.Align.LEFT);
            drawText(canvas, "BEDROCK CLICKGUI", 28f, 45f, 8f,
                colorMuted(), true, Paint.Align.LEFT);

            drawText(canvas, "×", width - 22f, 31f, 23f,
                colorMuted(), false, Paint.Align.CENTER);

            drawTabs(canvas);

            paint.setColor(0xFFE8EBF1);
            canvas.drawRect(12f, 110f, width - 14f, 111f, paint);

            List<Item> items = itemsForTab();
            float top = contentTop();
            float bottom = contentBottom();
            float rowH = rowHeight();
            float viewportHeight = Math.max(0f, bottom - top);
            float totalHeight = items.size() * rowH;
            int maxScroll = Math.max(0, (int) (totalHeight - viewportHeight));
            scrollOffset = Math.max(0, Math.min(scrollOffset, maxScroll));

            canvas.save();
            canvas.clipRect(0f, top, width, bottom);
            for (int i = 0; i < items.size(); i++) {
                float itemTop = top + i * rowH - scrollOffset;
                if (itemTop + rowH < top || itemTop > bottom) continue;
                drawItem(canvas, items.get(i), itemTop, i);
            }
            canvas.restore();

            if (totalHeight > viewportHeight && viewportHeight > 0f) {
                float trackX = width - 5f;
                float thumbHeight = Math.max(24f, viewportHeight * viewportHeight / totalHeight);
                float thumbTop = top + (viewportHeight - thumbHeight)
                    * (scrollOffset / (float) Math.max(1, maxScroll));
                paint.setColor(0xFFE0E4EC);
                canvas.drawRoundRect(new RectF(trackX, top, trackX + 2f, bottom),
                    1f, 1f, paint);
                paint.setColor(accent());
                canvas.drawRoundRect(new RectF(trackX, thumbTop, trackX + 2f,
                    thumbTop + thumbHeight), 1f, 1f, paint);
            }

            paint.setColor(0xFFE8EBF1);
            canvas.drawRect(12f, height - 29f, width - 14f, height - 28f, paint);
            drawText(canvas, "Arrastra el encabezado · ✦ para abrir/cerrar",
                width / 2f, height - 12f, 8f, colorMuted(), false, Paint.Align.CENTER);

            canvas.restore();
        }

        private void toggleItem(Item item) {
            if (item.type == ITEM_TOGGLE) {
                boolean value = !itemEnabled(item.key);
                if (KEY_TIMER.equals(item.key)) showTimer = value;
                else if (KEY_BATTERY.equals(item.key)) showBattery = value;
                else if (KEY_CLOCK.equals(item.key)) showClock = value;
                else if (KEY_TAG.equals(item.key)) showTag = value;
                else if (KEY_COMPACT.equals(item.key)) compactLayout = value;
                saveSettings();
            } else if (item.type == ITEM_CYCLE && KEY_OPACITY.equals(item.key)) {
                panelOpacity = panelOpacity <= 85 ? 92 : panelOpacity <= 92 ? 98 : 85;
                saveSettings();
            } else if (item.type == ITEM_ACTION) {
                if ("launch".equals(item.key)) {
                    Intent launch = getPackageManager().getLaunchIntentForPackage(getPackageName());
                    if (launch != null) {
                        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        try { startActivity(launch); } catch (RuntimeException ignored) {}
                    }
                } else if ("close".equals(item.key)) {
                    closePanel();
                } else if ("stop".equals(item.key)) {
                    stopOverlay();
                } else if ("save_profile".equals(item.key)) {
                    saveHudProfile();
                } else if ("load_profile".equals(item.key)) {
                    loadHudProfile();
                } else if ("reset_profile".equals(item.key)) {
                    resetHudProfile();
                } else if ("recenter".equals(item.key)) {
                    recenterPanel();
                } else if ("reset_button".equals(item.key)) {
                    resetFloatingButtonPosition();
                }
            }
            invalidate();
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            float x = event.getX() / density;
            float y = event.getY() / density;

            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    downRawX = event.getRawX();
                    downRawY = event.getRawY();
                    downLocalX = x;
                    downLocalY = y;
                    startX = panelParams.x;
                    startY = panelParams.y;
                    startScroll = scrollOffset;
                    moved = false;
                    movingPanel = y < 58f && x < widthDp() - 48f;
                    scrolling = y >= contentTop() && y < contentBottom();
                    return true;

                case MotionEvent.ACTION_MOVE:
                    float dx = event.getRawX() - downRawX;
                    float dy = event.getRawY() - downRawY;

                    if (movingPanel) {
                        if (Math.abs(dx) + Math.abs(dy) > dp(6)) moved = true;
                        if (moved) {
                            panelParams.x = startX + (int) dx;
                            panelParams.y = startY + (int) dy;
                            try { windowManager.updateViewLayout(this, panelParams); }
                            catch (RuntimeException ignored) {}
                        }
                    } else if (scrolling) {
                        if (Math.abs(dy) > dp(6)) moved = true;
                        if (moved) {
                            scrollOffset = startScroll + (int) ((downRawY - event.getRawY()) / density);
                            invalidate();
                        }
                    }
                    return true;

                case MotionEvent.ACTION_UP:
                    if (!moved) {
                        if (y < 58f && x >= widthDp() - 48f) {
                            closePanel();
                        } else if (y >= 67f && y <= 108f) {
                            float tabWidth = (widthDp() - 20f) / TABS.length;
                            int index = (int) ((x - 10f) / tabWidth);
                            if (index >= 0 && index < TABS.length) {
                                selectedTab = TABS[index];
                                scrollOffset = 0;
                                invalidate();
                            }
                        } else if (y >= contentTop() && y < contentBottom()) {
                            List<Item> items = itemsForTab();
                            int index = (int) ((y - contentTop() + scrollOffset) / rowHeight());
                            if (index >= 0 && index < items.size()) {
                                toggleItem(items.get(index));
                            }
                        }
                    }
                    performClick();
                    return true;
            }
            return true;
        }

        @Override public boolean performClick() {
            super.performClick();
            return true;
        }
    }
}
