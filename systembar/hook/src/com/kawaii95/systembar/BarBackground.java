package com.kawaii95.systembar;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/** The status bar itself: a raised Win95 strip, like the launcher's StatusStrip (border 2, bevel 2). */
final class BarBackground extends Drawable {
    private final Paint p = new Paint();

    @Override
    public void draw(Canvas c) {
        Rect r = getBounds();
        Pix.box(c, p, r.left, r.top, r.width(), r.height(), Look.ground, Look.ink, Look.bevel, true,
                Look.px(2), Look.px(2));
    }

    @Override
    public void setAlpha(int alpha) {}

    @Override
    public void setColorFilter(ColorFilter cf) {}

    @Override
    public int getOpacity() {
        return PixelFormat.OPAQUE;
    }
}
