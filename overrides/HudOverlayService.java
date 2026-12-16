package com.afterdarkz.astrx;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.Context;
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

import java.util.Locale;

public final class HudOverlayService extends Service {
    private static final String CHANNEL_ID = "astryx_hud";
    private static final int NOTIFICATION_ID = 7314;
    private static final String PREFS = "astryx_hud";
    private static final String KEY_CROSSHAIR = "crosshair";
    private static final String KEY_TIMER = "session_timer";

    private WindowManager windowManager;
    private WindowManager.LayoutParams canvasParams;
    private WindowManager.LayoutParams buttonParams;
    private WindowManager.LayoutParams panelParams;
    private HudCanvas hudCanvas;
    private FloatingButton floatingButton;
    private ControlPanel controlPanel;
    private boolean panelAdded;
    private boolean showCrosshair;
    private boolean showTimer;
    private long sessionStartedAt;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final Runnable refreshTask = new Runnable() {
        @Override public void run() {
            if (hudCanvas != null) hudCanvas.invalidate();
            if (!isFinishing()) handler.postDelayed(this, 1000L);
        }
    };

    private boolean finishing;

    private boolean isFinishing() {
        return finishing;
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

        if (intent != null && "STOP".equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }

        loadSettings();
        if (hudCanvas == null) {
            attachOverlay();
        } else {
            if (hudCanvas != null) hudCanvas.invalidate();
            if (controlPanel != null) controlPanel.invalidate();
        }
        return START_STICKY;
    }

    public static void setSetting(Context context, String key, boolean enabled) {
        if (!KEY_CROSSHAIR.equals(key) && !KEY_TIMER.equals(key)) return;
        context.getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putBoolean(key, enabled)
            .apply();

        if (Settings.canDrawOverlays(context)) {
            Intent update = new Intent(context, HudOverlayService.class);
            update.setAction("UPDATE");
            try {
                if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(update);
                else context.startService(update);
            } catch (RuntimeException ignored) {
                // The saved setting is applied the next time the overlay starts.
            }
        }
    }

    private void loadSettings() {
        android.content.SharedPreferences prefs =
            getSharedPreferences(PREFS, MODE_PRIVATE);
        showCrosshair = prefs.getBoolean(KEY_CROSSHAIR, true);
        showTimer = prefs.getBoolean(KEY_TIMER, false);
    }

    private void saveSettings() {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putBoolean(KEY_CROSSHAIR, showCrosshair)
            .putBoolean(KEY_TIMER, showTimer)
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
        // Stay below Android's default obscuring-opacity limit so game touches pass through.
        canvasParams.alpha = 0.75f;
        try {
            windowManager.addView(hudCanvas, canvasParams);
        } catch (RuntimeException error) {
            hudCanvas = null;
            stopSelf();
            return;
        }

        floatingButton = new FloatingButton();
        buttonParams = new WindowManager.LayoutParams(
            dp(52),
            dp(52),
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        );
        buttonParams.gravity = Gravity.TOP | Gravity.START;
        buttonParams.x = dp(18);
        buttonParams.y = dp(150);
        try {
            windowManager.addView(floatingButton, buttonParams);
        } catch (RuntimeException error) {
            stopSelf();
            return;
        }

        handler.removeCallbacks(refreshTask);
        handler.post(refreshTask);
    }

    private int overlayWindowType() {
        return Build.VERSION.SDK_INT >= 26
            ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            : WindowManager.LayoutParams.TYPE_PHONE;
    }

    private void openPanel() {
        if (panelAdded || finishing) return;
        controlPanel = new ControlPanel();
        panelParams = new WindowManager.LayoutParams(
            dp(286),
            dp(224),
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        );
        panelParams.gravity = Gravity.TOP | Gravity.START;
        panelParams.x = dp(18);
        panelParams.y = dp(215);

        try {
            windowManager.addView(controlPanel, panelParams);
            panelAdded = true;
        } catch (RuntimeException error) {
            controlPanel = null;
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

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationChannel channel = new NotificationChannel(
            CHANNEL_ID, "ASTRYX HUD", NotificationManager.IMPORTANCE_LOW
        );
        channel.setDescription("Mantiene activo el HUD visual de ASTRYX sobre Minecraft.");
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager != null) manager.createNotificationChannel(channel);
    }

    private Notification buildNotification() {
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(this, CHANNEL_ID)
            : new Notification.Builder(this);
        return builder
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("ASTRYX HUD activo")
            .setContentText("La mira y el cronómetro se muestran sobre Minecraft.")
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

    private final class HudCanvas extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float density = getResources().getDisplayMetrics().density;

        HudCanvas() {
            super(HudOverlayService.this);
            setLayerType(View.LAYER_TYPE_HARDWARE, null);
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            canvas.save();
            canvas.scale(density, density);
            float width = getWidth() / density;
            float height = getHeight() / density;

            if (showCrosshair) {
                float cx = width / 2f;
                float cy = height / 2f;
                paint.setColor(Color.WHITE);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2.2f);
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setShadowLayer(2.5f, 0f, 0f, Color.BLACK);
                float gap = 5f;
                float arm = 8f;
                canvas.drawLine(cx - gap - arm, cy, cx - gap, cy, paint);
                canvas.drawLine(cx + gap, cy, cx + gap + arm, cy, paint);
                canvas.drawLine(cx, cy - gap - arm, cx, cy - gap, paint);
                canvas.drawLine(cx, cy + gap, cx, cy + gap + arm, paint);
                paint.clearShadowLayer();
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(cx, cy, 1.4f, paint);
            }

            if (showTimer) {
                String timer = "ASTRYX  " + elapsedText();
                paint.setTextSize(12f);
                paint.setTypeface(android.graphics.Typeface.create(
                    "sans-serif-medium", android.graphics.Typeface.BOLD
                ));
                float textWidth = paint.measureText(timer);
                float left = 16f;
                float top = 82f;
                RectF pill = new RectF(left, top, left + textWidth + 22f, top + 30f);
                paint.setColor(0xCC171B28);
                canvas.drawRoundRect(pill, 10f, 10f, paint);
                paint.setColor(Color.WHITE);
                canvas.drawText(timer, left + 11f, top + 19.5f, paint);
            }
            canvas.restore();
        }
    }

    private final class FloatingButton extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float downRawX, downRawY, startX, startY;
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
            paint.setColor(0xE61B2030);
            canvas.drawCircle(size / 2f, size / 2f, size / 2f - 1f, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1f);
            paint.setColor(0x99FFFFFF);
            canvas.drawCircle(size / 2f, size / 2f, size / 2f - 1f, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFFFFD36B);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(25f);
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
                        buttonParams.x = (int) (startX + dx);
                        buttonParams.y = (int) (startY + dy);
                        try { windowManager.updateViewLayout(this, buttonParams); }
                        catch (RuntimeException ignored) {}
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    if (!dragged) openPanel();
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
        private float downX, downY, startX, startY;
        private boolean dragging;

        ControlPanel() {
            super(HudOverlayService.this);
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            canvas.save();
            canvas.scale(density, density);
            float width = getWidth() / density;
            float height = getHeight() / density;

            paint.setColor(0xF21A1F2C);
            canvas.drawRoundRect(new RectF(0, 0, width, height), 20f, 20f, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1f);
            paint.setColor(0x55FFFFFF);
            canvas.drawRoundRect(new RectF(0.5f, 0.5f, width - 0.5f, height - 0.5f), 20f, 20f, paint);
            paint.setStyle(Paint.Style.FILL);

            paint.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD));
            paint.setTextSize(17f);
            paint.setColor(Color.WHITE);
            canvas.drawText("✦  ASTRYX HUD", 16f, 27f, paint);
            paint.setTextAlign(Paint.Align.RIGHT);
            paint.setTextSize(20f);
            paint.setColor(0xFFB9C0CE);
            canvas.drawText("×", width - 16f, 27f, paint);
            paint.setTextAlign(Paint.Align.LEFT);
            paint.setTextSize(10f);
            paint.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL));
            paint.setColor(0xFFAEB6C7);
            canvas.drawText("Mueve el encabezado para recolocar", 16f, 45f, paint);

            drawToggle(canvas, 62f, "Crosshair", "Mira centrada", showCrosshair);
            drawToggle(canvas, 116f, "Session Timer", "Tiempo de esta sesión", showTimer);

            RectF stop = new RectF(14f, 174f, width - 14f, 211f);
            paint.setColor(0x33FF7777);
            canvas.drawRoundRect(stop, 10f, 10f, paint);
            paint.setTextSize(11f);
            paint.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD));
            paint.setColor(0xFFFFA5A5);
            paint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText("DETENER HUD", width / 2f, 197f, paint);
            paint.setTextAlign(Paint.Align.LEFT);
            canvas.restore();
        }

        private void drawToggle(Canvas canvas, float top, String title, String subtitle, boolean enabled) {
            float width = getWidth() / density;
            RectF row = new RectF(12f, top, width - 12f, top + 46f);
            paint.setColor(0xFF282F40);
            canvas.drawRoundRect(row, 10f, 10f, paint);

            paint.setTextAlign(Paint.Align.LEFT);
            paint.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD));
            paint.setTextSize(12f);
            paint.setColor(Color.WHITE);
            canvas.drawText(title, 23f, top + 18f, paint);

            paint.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL));
            paint.setTextSize(9f);
            paint.setColor(0xFFAEB6C7);
            canvas.drawText(subtitle, 23f, top + 33f, paint);

            RectF chip = new RectF(width - 61f, top + 12f, width - 22f, top + 34f);
            paint.setColor(enabled ? 0xFF3F9C79 : 0xFF626B7D);
            canvas.drawRoundRect(chip, 11f, 11f, paint);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(9f);
            paint.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD));
            paint.setColor(Color.WHITE);
            canvas.drawText(enabled ? "ON" : "OFF", width - 41.5f, top + 26.5f, paint);
            paint.setTextAlign(Paint.Align.LEFT);
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            float x = event.getX() / density;
            float y = event.getY() / density;
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    downX = event.getRawX();
                    downY = event.getRawY();
                    startX = panelParams.x;
                    startY = panelParams.y;
                    dragging = false;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (y < 53f) {
                        float dx = event.getRawX() - downX;
                        float dy = event.getRawY() - downY;
                        if (Math.abs(dx) + Math.abs(dy) > dp(5)) dragging = true;
                        if (dragging) {
                            panelParams.x = (int) (startX + dx);
                            panelParams.y = (int) (startY + dy);
                            try { windowManager.updateViewLayout(this, panelParams); }
                            catch (RuntimeException ignored) {}
                        }
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    if (!dragging) {
                        if (y < 52f && x > (getWidth() / density) - 55f) {
                            closePanel();
                        } else if (y >= 62f && y < 111f) {
                            showCrosshair = !showCrosshair;
                            saveSettings();
                        } else if (y >= 116f && y < 166f) {
                            showTimer = !showTimer;
                            saveSettings();
                        } else if (y >= 174f) {
                            stopOverlay();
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
