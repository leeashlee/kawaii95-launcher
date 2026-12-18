package com.kawaii95.systembar;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.view.View;

/**
 * The shade header as a Win95 taskbar docked at the top, like the launcher's Taskbar: a raised
 * band with a "✿ Start" button on the left (the header clock's touch area; it opens the launcher)
 * and the sunken tray on the right, which now also shows the time.
 */
final class Taskbar extends Drawable {
    static final String START = "✿ Start";
    private final View clock;
    private final Paint p = new Paint();
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect tb = new Rect();

    Taskbar(View clock) {
        this.clock = clock;
        text.setTypeface(Look.title);
        text.setTextSize(Look.px(24));
    }

    /** The Start button's box in the header, in header coordinates. */
    Rect start(Rect band) {
        int h = Math.min(band.height() - 2 * Look.px(7), Look.px(36));
        int w = (int) Math.ceil(text.measureText(START)) + 2 * Look.px(12);
        int x = band.left + Look.px(10), y = band.top + (band.height() - h) / 2;
        return new Rect(x, y, x + w, y + h);
    }

    @Override
    public void draw(Canvas c) {
        Rect full = getBounds();
        // The header is as tall as the big layout; the taskbar is only its slim row.
        int row = clock != null && clock.getBottom() > 0 ? clock.getBottom() + Look.px(2) : full.height();
        Rect b = new Rect(full.left, full.top, full.right, full.top + Math.min(full.height(), row));
        int line = Look.px(2), bevel = Look.px(3);
        Pix.box(c, p, b.left, b.top, b.width(), b.height(), Look.ground, Look.ink, Look.bevel, true, line, bevel);
        Rect s = start(b);
        boolean down = clock != null && clock.isPressed();
        // BevelButton: bar1 fill, raised; pressed sinks in.
        Pix.box(c, p, s.left, s.top, s.width(), s.height(), Look.bar1, Look.ink, Look.charge, !down, line, bevel);
        text.setColor(Look.ink);
        text.getTextBounds(START, 0, START.length(), tb);
        float tx = s.left + (s.width() - text.measureText(START)) / 2f + (down ? Look.px(1) : 0);
        float ty = s.top + (s.height() + tb.height()) / 2f - tb.bottom + (down ? Look.px(1) : 0);
        c.drawText(START, tx, ty, text);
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
