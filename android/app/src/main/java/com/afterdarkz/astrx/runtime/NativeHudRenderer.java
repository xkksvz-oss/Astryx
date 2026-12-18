package com.afterdarkz.astrx.runtime;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;

import org.levimc.launcher.core.mods.inbuilt.ExternalModBridge;

import java.io.File;
import java.io.FileOutputStream;
import java.util.HashMap;
import java.util.Map;

/** Renders BedrockTools' real Preloader draw-command stream over Minecraft. */
final class NativeHudRenderer {
    private final Activity activity;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path triangle = new Path();
    private final RectF imageBounds = new RectF();
    private final Map<String, Bitmap> images = new HashMap<>();
    private final Map<String, Typeface> fonts = new HashMap<>();

    private long revision = Long.MIN_VALUE;
    private int[] types = new int[0];
    private float[] rects = new float[0];
    private int[] colors = new int[0];
    private float[] sizes = new float[0];
    private String[] texts = new String[0];
    private String[] fontIds = new String[0];
    private String[] imageIds = new String[0];

    NativeHudRenderer(Activity activity) { this.activity = activity; }

    void setSurfaceSize(int width, int height) {
        ExternalModBridge.setHudSurfaceSize(width, height);
    }

    void draw(Canvas canvas) {
        refreshSnapshot();
        final int count = Math.min(types.length, Math.min(colors.length, sizes.length));
        for (int i = 0; i < count; i++) {
            final int offset = i * 6;
            if (offset + 5 >= rects.length) break;
            final float x = resolve(rects[offset], canvas.getWidth(), 20000f, 10000f);
            final float y = resolve(rects[offset + 1], canvas.getHeight(), 20000f, 10000f);
            final float w = rects[offset + 2];
            final float h = rects[offset + 3];
            final float x3 = rects[offset + 4];
            final float y3 = rects[offset + 5];
            paint.setColor(colors[i]);
            paint.setStrokeWidth(Math.max(1f, sizes[i]));
            paint.setStyle(Paint.Style.FILL);
            switch (types[i]) {
                case 0: drawText(canvas, i, x, y, w, h, x3); break;
                case 1:
                    paint.setStyle(Paint.Style.STROKE);
                    if (x3 > 0f) canvas.drawRoundRect(x, y, x + w, y + h, x3, x3, paint);
                    else canvas.drawRect(x, y, x + w, y + h, paint);
                    break;
                case 2: {
                    paint.setStyle(Paint.Style.STROKE);
                    float endX = resolve(rects[offset] + w, canvas.getWidth(), 20000f, 10000f);
                    float endY = resolve(rects[offset + 1] + h, canvas.getHeight(), 20000f, 10000f);
                    canvas.drawLine(x, y, endX, endY, paint);
                    break;
                }
                case 3:
                    if (x3 > 0f) canvas.drawRoundRect(x, y, x + w, y + h, x3, x3, paint);
                    else canvas.drawRect(x, y, x + w, y + h, paint);
                    break;
                case 4: canvas.drawCircle(x, y, sizes[i], paint); break;
                case 5: {
                    triangle.rewind();
                    triangle.moveTo(x, y);
                    triangle.lineTo(resolve(w, canvas.getWidth(), 20000f, 10000f),
                            resolve(h, canvas.getHeight(), 20000f, 10000f));
                    triangle.lineTo(resolve(x3, canvas.getWidth(), 20000f, 10000f),
                            resolve(y3, canvas.getHeight(), 20000f, 10000f));
                    triangle.close();
                    canvas.drawPath(triangle, paint);
                    break;
                }
                case 6: {
                    Bitmap bitmap = imageAt(i);
                    if (bitmap != null) {
                        imageBounds.set(x, y, x + w, y + h);
                        canvas.drawBitmap(bitmap, null, imageBounds, paint);
                    }
                    break;
                }
                default: break;
            }
        }
    }

    private void refreshSnapshot() {
        long nextRevision = ExternalModBridge.getDrawCommandsRevision();
        if (nextRevision >= 0L && nextRevision == revision) return;
        Object[] snapshot = ExternalModBridge.getDrawCommands();
        revision = nextRevision;
        if (snapshot == null || snapshot.length < 8) {
            types = new int[0]; rects = new float[0]; colors = new int[0];
            sizes = new float[0]; texts = new String[0]; fontIds = new String[0];
            imageIds = new String[0];
            return;
        }
        types = snapshot[0] instanceof int[] ? (int[]) snapshot[0] : new int[0];
        rects = snapshot[1] instanceof float[] ? (float[]) snapshot[1] : new float[0];
        colors = snapshot[2] instanceof int[] ? (int[]) snapshot[2] : new int[0];
        sizes = snapshot[3] instanceof float[] ? (float[]) snapshot[3] : new float[0];
        texts = snapshot[4] instanceof String[] ? (String[]) snapshot[4] : new String[0];
        fontIds = snapshot[6] instanceof String[] ? (String[]) snapshot[6] : new String[0];
        imageIds = snapshot[7] instanceof String[] ? (String[]) snapshot[7] : new String[0];
    }

    private void drawText(Canvas canvas, int index, float x, float y,
                          float width, float height, float backgroundBits) {
        String value = index < texts.length ? texts[index] : null;
        if (value == null) return;
        Typeface typeface = fontAt(index);
        paint.setTypeface(typeface == null ? Typeface.DEFAULT : typeface);
        paint.setTextSize(Math.max(1f, sizes[index]));
        paint.setStyle(Paint.Style.FILL);
        if (backgroundBits != 0f) {
            float textWidth = paint.measureText(value);
            float left = x;
            if (width == -1f) left = x - textWidth;
            else if (width == -2f) left = x - textWidth / 2f;
            int oldColor = paint.getColor();
            paint.setColor(Float.floatToRawIntBits(backgroundBits));
            canvas.drawRect(left - 4f, y - sizes[index] * 0.9f,
                    left + textWidth + 4f, y + sizes[index] * 0.1f + 4f, paint);
            paint.setColor(oldColor);
        }
        paint.setShadowLayer(3f, 1f, 1f, 0xFF000000);
        if (width > 0f && height > 0f) {
            paint.setTextAlign(Paint.Align.CENTER);
            float baseline = y + height / 2f - (paint.descent() + paint.ascent()) / 2f;
            canvas.drawText(value, x + width / 2f, baseline, paint);
        } else {
            if (width == -1f) paint.setTextAlign(Paint.Align.RIGHT);
            else if (width == -2f) paint.setTextAlign(Paint.Align.CENTER);
            else paint.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(value, x, y, paint);
        }
        paint.clearShadowLayer();
    }

    private Typeface fontAt(int index) {
        if (index >= fontIds.length) return null;
        String id = fontIds[index];
        if (id == null || id.isEmpty()) return null;
        Typeface cached = fonts.get(id);
        if (cached != null) return cached;
        Typeface result = null;
        File temp = null;
        try {
            byte[] bytes = ExternalModBridge.nativeGetRegisteredFontBytes(id);
            if (bytes != null && bytes.length > 0) {
                temp = File.createTempFile("astryx-font-", ".ttf", activity.getCacheDir());
                try (FileOutputStream out = new FileOutputStream(temp)) { out.write(bytes); }
                result = Typeface.createFromFile(temp);
            }
        } catch (Exception ignored) {
        } finally {
            if (temp != null) temp.delete();
        }
        fonts.put(id, result);
        return result;
    }

    private Bitmap imageAt(int index) {
        if (index >= imageIds.length) return null;
        String id = imageIds[index];
        if (id == null || id.isEmpty()) return null;
        Bitmap cached = images.get(id);
        if (cached != null) return cached;
        Bitmap result = null;
        try {
            Object[] data = ExternalModBridge.nativeGetRegisteredImage(id);
            if (data != null && data.length >= 2 && data[0] instanceof byte[]
                    && data[1] instanceof int[]) {
                byte[] rgba = (byte[]) data[0];
                int[] dimensions = (int[]) data[1];
                if (dimensions.length >= 2 && dimensions[0] > 0 && dimensions[1] > 0
                        && (long) dimensions[0] * dimensions[1] * 4L == rgba.length) {
                    int width = dimensions[0], height = dimensions[1];
                    int[] argb = new int[width * height];
                    for (int pixel = 0; pixel < argb.length; pixel++) {
                        int offset = pixel * 4;
                        int red = rgba[offset] & 0xFF;
                        int green = rgba[offset + 1] & 0xFF;
                        int blue = rgba[offset + 2] & 0xFF;
                        int alpha = rgba[offset + 3] & 0xFF;
                        argb[pixel] = (alpha << 24) | (red << 16) | (green << 8) | blue;
                    }
                    result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
                    result.setPixels(argb, 0, width, 0, 0, width, height);
                }
            }
        } catch (RuntimeException | LinkageError ignored) {
        }
        images.put(id, result);
        return result;
    }

    private static float resolve(float value, float extent, float centerMarker, float edgeMarker) {
        if (value <= -19000f) return extent / 2f + (value + centerMarker);
        if (value <= -9000f) return extent + (value + edgeMarker);
        return value;
    }
}
