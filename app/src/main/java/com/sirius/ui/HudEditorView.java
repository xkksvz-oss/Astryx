package com.sirius.ui;

import android.content.SharedPreferences;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

public final class HudEditorView extends View {
    public static final String PREFERENCES = "sirius_hud_layout";
    private static final int GOLD = Color.rgb(212, 175, 55);
    private static final int GOLD_LIGHT = Color.rgb(242, 208, 107);
    private static final int TEXT = Color.rgb(30, 31, 34);
    private static final int MUTED = Color.rgb(126, 127, 130);

    private final SharedPreferences preferences;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF panel = new RectF();
    private float xRatio;
    private float yRatio;
    private float downX;
    private float downY;
    private float startXRatio;
    private float startYRatio;
    private boolean dragging;
    private boolean showFps;
    private boolean showCps;

    public HudEditorView(Context context, SharedPreferences preferences) {
        super(context);
        if (preferences == null) throw new IllegalArgumentException("Preferences are required");
        this.preferences = preferences;
        xRatio = preferences.getFloat("position_x", 0.06f);
        yRatio = preferences.getFloat("position_y", 0.12f);
        showFps = preferences.getBoolean("show_fps", true);
        showCps = preferences.getBoolean("show_cps", true);
        setFocusable(true);
    }

    public boolean isFpsVisible() { return showFps; }
    public boolean isCpsVisible() { return showCps; }

    public void setFpsVisible(boolean visible) {
        showFps = visible;
        preferences.edit().putBoolean("show_fps", visible).apply();
        invalidate();
    }

    public void setCpsVisible(boolean visible) {
        showCps = visible;
        preferences.edit().putBoolean("show_cps", visible).apply();
        invalidate();
    }

    public void resetPosition() {
        xRatio = 0.06f;
        yRatio = 0.12f;
        persistPosition();
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float density = getResources().getDisplayMetrics().density;
        float width = getWidth();
        float height = getHeight();

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.rgb(249, 248, 244));
        canvas.drawColor(Color.rgb(249, 248, 244));

        paint.setColor(Color.rgb(235, 232, 223));
        paint.setStrokeWidth(Math.max(1f, density));
        float grid = 24f * density;
        for (float x = grid; x < width; x += grid) canvas.drawLine(x, 0, x, height, paint);
        for (float y = grid; y < height; y += grid) canvas.drawLine(0, y, width, y, paint);

        float panelWidth = Math.min(width * 0.62f, 250f * density);
        float panelHeight = (showFps && showCps ? 88f : 66f) * density;
        float maxX = Math.max(0f, width - panelWidth - 8f * density);
        float maxY = Math.max(0f, height - panelHeight - 8f * density);
        float left = 8f * density + xRatio * maxX;
        float top = 8f * density + yRatio * maxY;
        panel.set(left, top, left + panelWidth, top + panelHeight);

        paint.setShadowLayer(8f * density, 0, 2f * density, 0x22000000);
        paint.setColor(Color.WHITE);
        canvas.drawRoundRect(panel, 12f * density, 12f * density, paint);
        paint.clearShadowLayer();

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.2f * density);
        paint.setColor(0x88D4AF37);
        canvas.drawRoundRect(panel, 12f * density, 12f * density, paint);
        paint.setStyle(Paint.Style.FILL);

        float inset = 13f * density;
        paint.setColor(GOLD);
        canvas.drawCircle(panel.left + inset * 0.45f, panel.top + 17f * density,
                3.1f * density, paint);
        paint.setColor(TEXT);
        paint.setTypeface(android.graphics.Typeface.create(
                "sans-serif-medium", android.graphics.Typeface.NORMAL));
        paint.setTextSize(10f * density);
        canvas.drawText("SIRIUS HUD", panel.left + inset, panel.top + 20f * density, paint);

        float y = panel.top + 43f * density;
        paint.setTypeface(android.graphics.Typeface.create(
                "sans-serif-medium", android.graphics.Typeface.NORMAL));
        paint.setTextSize(11f * density);
        if (showFps) {
            paint.setColor(TEXT);
            canvas.drawText("FPS", panel.left + inset, y, paint);
            paint.setColor(GOLD);
            canvas.drawText("--", panel.left + inset + 43f * density, y, paint);
            y += 20f * density;
        }
        if (showCps) {
            paint.setColor(TEXT);
            canvas.drawText("CPS", panel.left + inset, y, paint);
            paint.setColor(GOLD);
            canvas.drawText("--", panel.left + inset + 43f * density, y, paint);
        }

        paint.setColor(MUTED);
        paint.setTextSize(8f * density);
        paint.setTypeface(android.graphics.Typeface.create(
                "sans-serif", android.graphics.Typeface.NORMAL));
        canvas.drawText("DRAG TO REPOSITION", 9f * density, height - 10f * density, paint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float density = getResources().getDisplayMetrics().density;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (panel.contains(event.getX(), event.getY())) {
                    dragging = true;
                    downX = event.getX();
                    downY = event.getY();
                    startXRatio = xRatio;
                    startYRatio = yRatio;
                    getParent().requestDisallowInterceptTouchEvent(true);
                    return true;
                }
                return false;
            case MotionEvent.ACTION_MOVE:
                if (dragging) {
                    float maxX = Math.max(1f, getWidth() - panel.width() - 8f * density);
                    float maxY = Math.max(1f, getHeight() - panel.height() - 8f * density);
                    xRatio = clamp(startXRatio + (event.getX() - downX) / maxX);
                    yRatio = clamp(startYRatio + (event.getY() - downY) / maxY);
                    persistPosition();
                    invalidate();
                    return true;
                }
                return false;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (dragging) {
                    dragging = false;
                    getParent().requestDisallowInterceptTouchEvent(false);
                    performClick();
                    return true;
                }
                return false;
            default:
                return dragging;
        }
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    private void persistPosition() {
        preferences.edit().putFloat("position_x", xRatio)
                .putFloat("position_y", yRatio).apply();
    }

    private float clamp(float value) {
        return Math.max(0f, Math.min(1f, value));
    }
}
