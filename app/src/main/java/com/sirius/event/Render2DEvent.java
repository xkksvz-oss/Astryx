package com.sirius.event;

import android.graphics.Canvas;

public final class Render2DEvent extends SiriusEvent {
    private final Canvas canvas;
    private final int width;
    private final int height;
    private final long deltaNanos;

    public Render2DEvent(Canvas canvas, int width, int height, long deltaNanos) {
        if (canvas == null) throw new IllegalArgumentException("canvas cannot be null");
        this.canvas = canvas;
        this.width = Math.max(0, width);
        this.height = Math.max(0, height);
        this.deltaNanos = Math.max(0L, deltaNanos);
    }

    public Canvas getCanvas() { return canvas; }
    public int getWidth() { return width; }
    public int getHeight() { return height; }
    public long getDeltaNanos() { return deltaNanos; }
}
