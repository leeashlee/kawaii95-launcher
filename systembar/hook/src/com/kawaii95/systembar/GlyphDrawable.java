package com.kawaii95.systembar;

import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/**
 * One pixel icon from {@link QsGlyphs}, centred in a square of {@code box} cells. Draws in the
 * ink unless an ImageView tints it: SystemUI tints tile icons, and we keep that tint at the ink.
 */
final class GlyphDrawable extends Drawable {
    private final String[] grid;
    private final int box;
    private final Paint paint = new Paint();

    {
        paint.setFilterBitmap(false);
        paint.setAntiAlias(false);
    }
    private int color = Look.ink;
    private boolean tinted;

    /** Design px per cell for the intrinsic size; 0 means the default 2x. */
    private final int cellPx;

    GlyphDrawable(String[] grid, int box) {
        this(grid, box, 0);
    }

    GlyphDrawable(String[] grid, int box, int cellPx) {
        this.grid = grid;
        this.box = box;
        this.cellPx = cellPx;
    }

    String[] grid() {
        return grid;
    }

    private int cell() {
        return cellPx > 0 ? cellPx : 2 * Look.art;
    }

    @Override
    public int getIntrinsicWidth() {
        return box * cell();
    }

    @Override
    public int getIntrinsicHeight() {
        return box * cell();
    }

    @Override
    public void draw(Canvas c) {
        Rect b = getBounds();
        // Whole design pixels per cell when the view is bigger than our box, so it stays crisp.
        int cell = Math.max(1, Math.min(b.width(), b.height()) / box);
        int w = grid[0].length() * cell, h = grid.length * cell;
        int x0 = b.left + (b.width() - w) / 2, y0 = b.top + (b.height() - h) / 2;
        paint.setColor(tinted ? color : Look.ink);
        dst.set(x0, y0, x0 + w, y0 + h);
        // One draw: the grid as a 1 px-per-cell mask, scaled up without smoothing, in the paint's colour.
        c.drawBitmap(mask(grid), null, dst, paint);
    }

    private final Rect dst = new Rect();
    private static final java.util.Map<String[], Bitmap> masks = new java.util.IdentityHashMap<>();

    /** The grid as an alpha mask, made once per grid (grids are shared constants). */
    private static synchronized Bitmap mask(String[] grid) {
        Bitmap m = masks.get(grid);
        if (m != null) return m;
        int w = grid[0].length(), h = grid.length;
        int[] px = new int[w * h];
        for (int r = 0; r < h; r++) {
            String row = grid[r];
            for (int k = 0; k < Math.min(w, row.length()); k++) if (row.charAt(k) == '#') px[r * w + k] = 0xFF000000;
        }
        m = Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888).extractAlpha();
        masks.put(grid, m);
        return m;
    }

    @Override
    public void setTintList(ColorStateList tint) {
        tinted = tint != null;
        if (tinted) color = tint.getColorForState(getState(), tint.getDefaultColor());
        invalidateSelf();
    }

    @Override
    public void setAlpha(int alpha) {
        paint.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(ColorFilter cf) {}

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
