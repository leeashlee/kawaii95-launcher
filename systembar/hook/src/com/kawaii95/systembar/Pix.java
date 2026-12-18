package com.kawaii95.systembar;

import android.graphics.Canvas;
import android.graphics.Paint;

/** Drawing helpers shared with the launcher's look (components/Win95.kt, status/StatusStrip.kt). */
final class Pix {
    static void rect(Canvas c, Paint p, int color, float x, float y, float w, float h) {
        p.setColor(color);
        c.drawRect(x, y, x + w, y + h, p);
    }

    /**
     * Win95 box, like Modifier.win95Box: fill, a light/shade bevel inside a solid border.
     * Sunken boxes use a thinner light edge, as the launcher does.
     */
    static void box(Canvas c, Paint p, float x, float y, float w, float h, int fill, int border, int shade,
                    boolean raised, int b, int v) {
        rect(c, p, fill, x, y, w, h);
        int tl = raised ? Look.WHITE : shade;
        int br = raised ? shade : Look.WHITE;
        int brW = raised ? v : Math.max(1, v - 1);
        if (v > 0) {
            rect(c, p, br, x + b, y + h - b - brW, w - 2 * b, brW);
            rect(c, p, br, x + w - b - brW, y + b, brW, h - 2 * b);
            rect(c, p, tl, x + b, y + b, w - 2 * b, v);
            rect(c, p, tl, x + b, y + b, v, h - 2 * b);
        }
        rect(c, p, border, x, y, w, b);
        rect(c, p, border, x, y + h - b, w, b);
        rect(c, p, border, x, y, b, h);
        rect(c, p, border, x + w - b, y, b, h);
    }

    /** Lit test for grid digits; '#' is always on. */
    interface Lit {
        boolean lit(int d);
    }

    /** PixelGrid: '.' empty, '#' on, 'r' accent, a digit on when lit(digit), else drawn in the off colour. */
    static void grid(Canvas c, Paint p, String[] g, float x, float y, float cell, int on, int off, Lit lit) {
        for (int r = 0; r < g.length; r++) {
            String row = g[r];
            for (int k = 0; k < row.length(); k++) {
                char ch = row.charAt(k);
                if (ch == '.') continue;
                int color;
                if (ch == 'r') color = Look.accent;
                else color = ch == '#' || (lit != null && Character.isDigit(ch) && lit.lit(ch - '0')) ? on : off;
                rect(c, p, color, x + k * cell, y + r * cell, cell, cell);
            }
        }
    }

    static int gridW(String[] g) {
        return g[0].length();
    }

    private Pix() {}
}
