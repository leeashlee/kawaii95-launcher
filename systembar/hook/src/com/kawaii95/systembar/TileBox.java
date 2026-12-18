package com.kawaii95.systembar;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/**
 * A quick-settings tile, as the design's QsTile: on is bar1 and pressed in, off is paper and
 * raised, unavailable is off with the contents faded (SystemUI fades them).
 */
final class TileBox extends Drawable {
    private final Paint paint = new Paint();
    /** Tile.State: 0 unavailable, 1 off, 2 on. */
    int state = 1;
    boolean focused;

    @Override
    public void draw(Canvas c) {
        Rect b = getBounds();
        // SystemUI squeezes a tile to a sliver while it animates in: draw nothing until it's tile-sized.
        if (b.width() < Look.px(24) || b.height() < Look.px(24)) return;
        boolean on = state == 2;
        int line = Look.px(2), bevel = Look.px(3);
        Pix.box(c, paint, b.left, b.top, b.width(), b.height(), on ? Look.bar1 : Look.WHITE, Look.ink,
                on ? Look.charge : Look.bevel, !on, line, bevel);
        if (focused) {
            // D-pad focus: a dotted inner ring, like a Win95 focus rectangle.
            int in = line + bevel + Look.px(2), d = Look.px(2);
            paint.setColor(Look.ink);
            for (int x = b.left + in; x < b.right - in; x += 2 * d) {
                c.drawRect(x, b.top + in, x + d, b.top + in + d, paint);
                c.drawRect(x, b.bottom - in - d, x + d, b.bottom - in, paint);
            }
            for (int y = b.top + in; y < b.bottom - in; y += 2 * d) {
                c.drawRect(b.left + in, y, b.left + in + d, y + d, paint);
                c.drawRect(b.right - in - d, y, b.right - in, y + d, paint);
            }
        }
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
