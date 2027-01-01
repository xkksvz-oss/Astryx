package com.sirius.ui;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.sirius.MainActivity;

public final class SiriusOverlayService extends Service {
    private static final String TAG = "SIRIUS-Overlay";
    private static final String CHANNEL_ID = "sirius_overlay";
    private static final int NOTIFICATION_ID = 4101;

    private static volatile boolean running;

    private WindowManager windowManager;
    private View orbView;
    private View panelView;
    private WindowManager.LayoutParams orbParams;
    private WindowManager.LayoutParams panelParams;
    private int screenWidth;
    private int screenHeight;
    private int touchSlop;
    private float downRawX;
    private float downRawY;
    private int downX;
    private int downY;
    private boolean dragging;

    public static boolean isRunning() {
        return running;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        touchSlop = ViewConfiguration.get(this).getScaledTouchSlop();
        updateDisplaySize();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                && !Settings.canDrawOverlays(this))) {
            stopSelf(startId);
            return START_NOT_STICKY;
        }

        startAsForegroundService();
        try {
            attachOrb();
        } catch (RuntimeException exception) {
            Log.e(TAG, "Could not attach overlay window", exception);
            stopSelf(startId);
        }
        return START_NOT_STICKY;
    }

    private void startAsForegroundService() {
        NotificationManager manager =
                (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, "SIRIUS floating overlay", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Keeps the SIRIUS floating control available");
            manager.createNotificationChannel(channel);
        }

        Intent openApp = new Intent(this, MainActivity.class);
        openApp.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                this, 0, openApp, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification notification = new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_menu_view)
                .setContentTitle("SIRIUS overlay active")
                .setContentText("Floating companion controls are available")
                .setCategory(Notification.CATEGORY_SERVICE)
                .setOngoing(true)
                .setContentIntent(pendingIntent)
                .build();

        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    private void updateDisplaySize() {
        Point size = new Point();
        windowManager.getDefaultDisplay().getRealSize(size);
        screenWidth = Math.max(size.x, dp(200));
        screenHeight = Math.max(size.y, dp(300));
    }

    private void attachOrb() {
        if (orbView != null) return;

        TextView orb = new TextView(this);
        orb.setText("✦");
        orb.setTextColor(Color.rgb(242, 208, 107));
        orb.setTextSize(25);
        orb.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        orb.setGravity(Gravity.CENTER);
        orb.setContentDescription("SIRIUS floating controls. Tap to open, drag to move.");
        GradientDrawable orbBackground = new GradientDrawable();
        orbBackground.setShape(GradientDrawable.OVAL);
        orbBackground.setColor(Color.rgb(29, 30, 32));
        orbBackground.setStroke(dp(1), Color.rgb(212, 175, 55));
        orb.setBackground(orbBackground);
        orb.setElevation(dp(7));
        orb.setOnTouchListener(this::handleOrbTouch);

        orbParams = new WindowManager.LayoutParams(
                dp(48), dp(48),
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT);
        orbParams.gravity = Gravity.TOP | Gravity.LEFT;
        orbParams.x = Math.max(dp(8), screenWidth - dp(58));
        orbParams.y = Math.max(dp(90), screenHeight / 2);

        orbView = orb;
        windowManager.addView(orbView, orbParams);
        running = true;
        Log.i(TAG, "Floating orb attached");
    }

    private boolean handleOrbTouch(View view, MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downRawX = event.getRawX();
                downRawY = event.getRawY();
                downX = orbParams.x;
                downY = orbParams.y;
                dragging = false;
                return true;

            case MotionEvent.ACTION_MOVE:
                float dx = event.getRawX() - downRawX;
                float dy = event.getRawY() - downRawY;
                if (!dragging && (Math.abs(dx) > touchSlop || Math.abs(dy) > touchSlop)) {
                    dragging = true;
                }
                if (dragging) {
                    orbParams.x = clamp(downX + Math.round(dx), dp(4),
                            screenWidth - dp(52));
                    orbParams.y = clamp(downY + Math.round(dy), dp(4),
                            screenHeight - dp(52));
                    windowManager.updateViewLayout(orbView, orbParams);
                }
                return true;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (dragging) {
                    orbParams.x = orbParams.x + dp(24) < screenWidth / 2
                            ? dp(8) : screenWidth - dp(56);
                    orbParams.x = clamp(orbParams.x, dp(4), screenWidth - dp(52));
                    windowManager.updateViewLayout(orbView, orbParams);
                } else if (event.getActionMasked() == MotionEvent.ACTION_UP) {
                    view.performClick();
                    togglePanel();
                }
                dragging = false;
                return true;

            default:
                return true;
        }
    }

    private void togglePanel() {
        if (panelView != null) {
            detachPanel();
            return;
        }

        LinearLayout panel = buildPanel();
        panelParams = new WindowManager.LayoutParams(
                dp(224), WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT);
        panelParams.gravity = Gravity.TOP | Gravity.LEFT;
        int panelLeft = orbParams.x > screenWidth / 2
                ? orbParams.x - dp(176) : orbParams.x;
        panelParams.x = clamp(panelLeft, dp(8), screenWidth - dp(232));
        panelParams.y = clamp(orbParams.y + dp(56), dp(8), screenHeight - dp(205));

        panelView = panel;
        try {
            windowManager.addView(panelView, panelParams);
            Log.i(TAG, "Overlay panel opened");
        } catch (RuntimeException exception) {
            panelView = null;
            Log.e(TAG, "Could not open overlay panel", exception);
        }
    }

    private LinearLayout buildPanel() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(15), dp(13), dp(15), dp(13));
        GradientDrawable background = new GradientDrawable();
        background.setColor(Color.rgb(255, 255, 253));
        background.setCornerRadius(dp(15));
        background.setStroke(dp(1), Color.rgb(232, 225, 204));
        root.setBackground(background);
        root.setElevation(dp(9));

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = label("SIRIUS", 13, Color.rgb(28, 29, 31), true);
        header.addView(title, new LinearLayout.LayoutParams(0,
                WindowManager.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = label("×", 21, Color.rgb(119, 120, 124), true);
        close.setGravity(Gravity.CENTER);
        close.setContentDescription("Close SIRIUS overlay panel");
        header.addView(close, new LinearLayout.LayoutParams(dp(30), dp(30)));
        close.setOnClickListener(v -> detachPanel());
        root.addView(header);

        View divider = new View(this);
        divider.setBackgroundColor(Color.rgb(232, 225, 204));
        LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, dp(1));
        dividerParams.topMargin = dp(8);
        dividerParams.bottomMargin = dp(11);
        root.addView(divider, dividerParams);

        addMetric(root, "FPS", "--");
        addMetric(root, "CPS", "--");

        TextView note = label("LIVE BEDROCK DATA NOT CONNECTED", 8,
                Color.rgb(119, 120, 124), true);
        note.setPadding(0, dp(9), 0, dp(8));
        root.addView(note);

        TextView stop = label("DISABLE FLOATING OVERLAY", 9,
                Color.rgb(28, 29, 31), true);
        stop.setGravity(Gravity.CENTER);
        stop.setPadding(dp(8), dp(10), dp(8), dp(10));
        GradientDrawable stopBackground = new GradientDrawable();
        stopBackground.setColor(Color.rgb(255, 252, 243));
        stopBackground.setCornerRadius(dp(9));
        stopBackground.setStroke(dp(1), Color.rgb(212, 175, 55));
        stop.setBackground(stopBackground);
        stop.setOnClickListener(v -> stopSelf());
        root.addView(stop);
        return root;
    }

    private void addMetric(LinearLayout parent, String name, String value) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = label(name, 11, Color.rgb(28, 29, 31), true);
        row.addView(label, new LinearLayout.LayoutParams(0,
                WindowManager.LayoutParams.WRAP_CONTENT, 1f));
        TextView number = label(value, 12, Color.rgb(212, 175, 55), true);
        row.addView(number);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, dp(25));
        parent.addView(row, params);
    }

    private TextView label(String value, float size, int color, boolean medium) {
        TextView text = new TextView(this);
        text.setText(value);
        text.setTextSize(size);
        text.setTextColor(color);
        text.setTypeface(Typeface.create(
                medium ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        return text;
    }

    private int clamp(int value, int min, int max) {
        if (max < min) return min;
        return Math.max(min, Math.min(max, value));
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void detachPanel() {
        if (panelView != null) {
            try {
                windowManager.removeView(panelView);
            } catch (IllegalArgumentException ignored) {
                Log.w(TAG, "Panel was already detached");
            }
            panelView = null;
        }
    }

    @Override
    public void onDestroy() {
        detachPanel();
        if (orbView != null) {
            try {
                windowManager.removeView(orbView);
            } catch (IllegalArgumentException ignored) {
                Log.w(TAG, "Orb was already detached");
            }
            orbView = null;
        }
        running = false;
        stopForeground(true);
        Log.i(TAG, "Floating overlay stopped");
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
