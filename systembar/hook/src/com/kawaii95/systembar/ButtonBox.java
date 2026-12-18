package com.kawaii95.systembar;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/** The design's BevelButton: a raised Win95 box, drawn 4 px in from the view's edges. Paper, or accent (bar2). */
final class ButtonBox extends Drawable {
    private final Paint paint = new Paint();
    boolean pressed;
    /** The accent variant (Clear all): bar2 with its darker shade. */
    boolean accent;
    /** The primary variant (play/pause): bar1 with its darker shade. */
    boolean primary;

    @Override
    public void draw(Canvas c) {
        Rect b = getBounds();
        int in = Look.px(4);
        Pix.box(c, paint, b.left + in, b.top + in, b.width() - 2 * in, b.height() - 2 * in,
                accent ? Look.bar2 : primary ? Look.bar1 : Look.WHITE, Look.ink, accent || primary ? Look.low : Look.bevel, !pressed, Look.px(2), Look.px(3));
    }

    @Override
    public boolean isStateful() {
        return true;
    }

    @Override
    protected boolean onStateChange(int[] state) {
        boolean p = false;
        for (int s : state) if (s == android.R.attr.state_pressed) p = true;
        if (p == pressed) return false;
        pressed = p;
        invalidateSelf();
        return true;
    }

    @Override
    public void setAlpha(int alpha) {}

    @Override
    public void setColorFilter(ColorFilter cf) {}

    @Override
    public void setTintList(android.content.res.ColorStateList tint) {}

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
