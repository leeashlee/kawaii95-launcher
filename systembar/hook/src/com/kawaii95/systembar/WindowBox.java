package com.kawaii95.systembar;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/**
 * A design window (settings.exe, music.exe, inbox): ink border, paper, Win95 bevel, a 4 px ink
 * drop shadow, and a coloured title bar with the title in Pixelify Sans. The shadow is drawn
 * inside the bounds, so the view leaves {@link #SHADOW} px free on the right and at the bottom.
 */
final class WindowBox extends Drawable {
    /** K95Size.TITLE_BAR_HEIGHT, K95Size.DROP_SHADOW. */
    static final int TITLE = 44, SHADOW = 4;
    /** Which bar colour: 1, 2 or 3. */
    private final int bar;
    private final String title;
    /** Where the window starts inside the bounds (SystemUI puts the header above our window). */
    int top;
    /** Where it ends inside the bounds (shadow included); -1 is the bounds' bottom. */
    int bottom = -1;
    /** Page dots in the title bar: count and current; 0 pages draws none. */
    int pages, page;
    boolean showPages = true;
    /** A pixel icon before the title (in place of a symbol character), or null. */
    String[] icon;
    /** A badge at the right of the title bar ("3 new"), or null. */
    String badge;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private GlyphDrawable glyph;

    WindowBox(String title, int bar) {
        this.title = title;
        this.bar = bar;
    }

    private int barColor() {
        return bar == 2 ? Look.bar2 : bar == 3 ? Look.bar3 : Look.bar1;
    }

    @Override
    public void draw(Canvas c) {
        Rect b = getBounds();
        int s = Look.px(SHADOW), line = Look.px(2);
        float x = b.left, y = b.top + top, w = b.width() - s;
        float h = (bottom >= 0 ? b.top + bottom : b.bottom) - y - s;
        if (h <= 0) return;
        paint.setAntiAlias(false);
        Pix.rect(c, paint, Look.ink, x + s, y + s, w, h);
        Pix.box(c, paint, x, y, w, h, Look.WHITE, Look.ink, Look.bevel, true, line, Look.px(3));
        // Title bar: across the top inside the border, with an ink line under it.
        int th = Look.px(TITLE);
        Pix.rect(c, paint, barColor(), x + line, y + line, w - 2 * line, th - line);
        Pix.rect(c, paint, Look.ink, x + line, y + th, w - 2 * line, line);
        paint.setAntiAlias(true);
        paint.setColor(Look.ink);
        paint.setTypeface(Look.title);
        paint.setTextSize(Look.px(28)); // K95Size.TITLE_BAR
        Paint.FontMetrics fm = paint.getFontMetrics();
        float base = y + line + (th - line - (fm.descent - fm.ascent)) / 2f - fm.ascent;
        float tx = x + line + Look.px(10);
        if (icon != null) {
            // 2 px cells: 28 px, the title's size.
            int cell = Look.px(2), sz = 14 * cell;
            if (glyph == null || glyph.grid() != icon) glyph = new GlyphDrawable(icon, 14, 2);
            int gy = Math.round(y + line + (th - line - sz) / 2f);
            glyph.setBounds(Math.round(tx), gy, Math.round(tx) + sz, gy + sz);
            glyph.draw(c);
            tx += sz + Look.px(8);
        }
        c.drawText(title, tx, base, paint);
        if (badge != null) {
            paint.setTypeface(Look.numbers);
            paint.setTextSize(Look.px(28)); // VT323 numbers read small: a size up from the design's 20
            Paint.FontMetrics bm = paint.getFontMetrics();
            float tw = paint.measureText(badge);
            int bh = Look.px(28), padX = Look.px(8);
            float bw = tw + 2 * padX, bx = x + w - line - Look.px(8) - bw, by = y + line + (th - line - bh) / 2f;
            paint.setAntiAlias(false);
            Pix.box(c, paint, bx, by, bw, bh, Look.ground, Look.ink, 0, true, line, 0);
            paint.setAntiAlias(true);
            paint.setColor(Look.ink);
            c.drawText(badge, bx + padX, by + (bh - (bm.descent - bm.ascent)) / 2f - bm.ascent, paint);
        }
        if (showPages && pages > 1) {
            paint.setAntiAlias(false);
            int d = Look.px(16), gap = Look.px(8);
            float dx = x + w - line - Look.px(6) - pages * d - (pages - 1) * gap;
            float dy = y + line + (th - line - d) / 2f;
            for (int i = 0; i < pages; i++, dx += d + gap) {
                Pix.box(c, paint, dx, dy, d, d, i == page ? Look.ink : Look.ground, Look.ink, 0, true, line, 0);
            }
        }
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
