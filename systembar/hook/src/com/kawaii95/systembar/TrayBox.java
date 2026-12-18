package com.kawaii95.systembar;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/**
 * The tray's sunken box, as the background of the whole system_icons row, so SystemUI's own
 * icons (Bluetooth, location…) sit inside it next to our TrayView. Like the launcher's tray:
 * win95Box(ground, bevel, bevel, raised = false, border = 1, bevel = 2), 4 px off the bar's edges.
 */
final class TrayBox extends Drawable {
    private final Paint p = new Paint();

    static float top(int h) {
        return (h - height(h)) / 2f;
    }

    static float height(int h) {
        return Math.min(h - 2 * Look.px(4), Look.px(30));
    }

    @Override
    public void draw(Canvas c) {
        Rect r = getBounds();
        Pix.box(c, p, r.left, r.top + top(r.height()), r.width(), height(r.height()), Look.ground, Look.bevel,
                Look.bevel, false, Look.px(1), Look.px(2));
    }

    @Override
    public void setAlpha(int alpha) {}

    @Override
    public void setColorFilter(ColorFilter cf) {}

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
