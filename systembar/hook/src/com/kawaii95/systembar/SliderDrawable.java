package com.kawaii95.systembar;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/**
 * The brightness slider, as the design's: a sunken track filled with bar3, a raised paper
 * thumb, a small sun on the left and a big one on the right. It is the SeekBar's progress
 * drawable (no separate thumb), so the level (0..10000) places the thumb. The suns sit in the
 * SeekBar's padding, outside our bounds: LEFT and RIGHT are that padding.
 */
final class SliderDrawable extends Drawable {
    static final int LEFT = 44, RIGHT = 60;
    private static final int TRACK = 16, THUMB_W = 28, THUMB_H = 52;
    private final Paint paint = new Paint();
    private final GlyphDrawable small = new GlyphDrawable(QsGlyphs.BY_NAME.get("sun"), 14);
    private final GlyphDrawable big = new GlyphDrawable(QsGlyphs.BY_NAME.get("sun"), 14);

    @Override
    public void draw(Canvas c) {
        Rect b = getBounds();
        int line = Look.px(2), th = Look.px(TRACK), tw = Look.px(THUMB_W), tH = Math.min(b.height(), Look.px(THUMB_H));
        int cy = b.centerY();
        // track, sunken
        Pix.box(c, paint, b.left, cy - th / 2f, b.width(), th, Look.ground, Look.ink, Look.bevel, false, line, Look.px(3));
        float frac = getLevel() / 10000f;
        float x = b.left + frac * (b.width() - tw);
        Pix.rect(c, paint, Look.bar3, b.left + line, cy - th / 2f + line + Look.px(2), x + tw / 2f - b.left - line,
                th - 2 * line - Look.px(2));
        Pix.box(c, paint, x, cy - tH / 2f, tw, tH, Look.WHITE, Look.ink, Look.bevel, true, line, Look.px(3));
        int s = Look.px(28), S = Look.px(42);
        small.setBounds(b.left - Look.px(LEFT) + Look.px(4), cy - s / 2, b.left - Look.px(LEFT) + Look.px(4) + s, cy + s / 2);
        small.draw(c);
        big.setBounds(b.right + Look.px(RIGHT) - Look.px(4) - S, cy - S / 2, b.right + Look.px(RIGHT) - Look.px(4), cy + S / 2);
        big.draw(c);
    }

    @Override
    protected boolean onLevelChange(int level) {
        invalidateSelf();
        return true;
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
