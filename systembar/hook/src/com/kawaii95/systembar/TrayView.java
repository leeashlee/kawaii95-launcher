package com.kawaii95.systembar;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.view.View;

/**
 * The sunken tray at the right end of the bar, drawn like the launcher's StatusStrip tray:
 * headphones, vibrate/mute, alarm, do-not-disturb, airplane or signal bars, Wi-Fi, battery and the VT323 percentage.
 * It replaces SystemUI's battery view and its alarm/DND/airplane/Wi-Fi/mobile icons; every
 * other status icon (Bluetooth, headset, vibrate…) stays SystemUI's own, tinted in the theme ink.
 */
final class TrayView extends View {
    // Grids from StatusStrip.kt
    private static final String[] WIFI = {
            ".3333333.",
            "3.......3",
            "..22222..",
            ".2.....2.",
            "...111...",
            "....0....",
    };
    private static final String[] DND = {
            "..###..",
            ".#...#.",
            "#.....#",
            "#.###.#",
            "#.....#",
            ".#...#.",
            "..###..",
    };
    private static final String[] ALARM = {
            "#.....#",
            ".#####.",
            "#..#..#",
            "#..#..#",
            "#..##.#",
            "#.....#",
            ".#####.",
    };
    private static final String[] PLANE = {
            "...#...",
            "...#...",
            "..###..",
            "#######",
            "...#...",
            "..###..",
            ".......",
    };
    // From subdisplay/glyphs.py (the outer screen's own status glyphs); 'r' = accent.
    private static final String[] MUTE = {
            "...#....",
            "..##....",
            "####r.r.",
            "####.r..",
            "####r.r.",
            "..##....",
            "...#....",
    };
    private static final String[] VIBRATE = {
            "..#####..",
            "#.#...#.#",
            "..#...#..",
            "#.#...#.#",
            "..#...#..",
            "#.#.#.#.#",
            "..#####..",
    };
    // New, same style: headphones (band over two ear cups).
    private static final String[] HEADSET = {
            "..###..",
            ".#...#.",
            "#.....#",
            "#.....#",
            "##...##",
            "##...##",
            "##...##",
    };
    private static final int ICON_SCALE = 2; // grids are drawn at 2 art px per cell

    private final Status s;
    /** Glyphs slots SystemUI currently wants shown (Hook.OnIconVisible). */
    private final java.util.HashMap<String, Boolean> shown = new java.util.HashMap<>();
    private final Refresh refresh = new Refresh(this);
    private final Paint p = new Paint();
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect bounds = new Rect();
    private final int pad, gap;

    TrayView(Context c) {
        super(c);
        s = Status.get(c);
        text.setTypeface(Look.numbers);
        text.setTextSize(Look.px(26));
        pad = Look.px(8);
        gap = Look.px(9);
        s.listen(refresh);
        Look.track(this);
        setContentDescription("Battery");
    }

    /** Called while SystemUI measures its row; redraw on the next frame if it changed. */
    void slot(String slot, boolean visible) {
        Boolean old = shown.put(slot, visible);
        if (old == null || old != visible) post(refresh);
    }

    private boolean shows(String slot) {
        return Boolean.TRUE.equals(shown.get(slot));
    }

    private String[] ringGlyph() {
        if (s.ringer == android.media.AudioManager.RINGER_MODE_SILENT) return MUTE;
        if (s.ringer == android.media.AudioManager.RINGER_MODE_VIBRATE) return VIBRATE;
        return null;
    }

    /** The header's tray also shows the time at its right end, like the Win95 taskbar. */
    private boolean clock;
    private final Runnable tick = () -> {
        requestLayout();
        invalidate();
    };

    void showClock() {
        if (clock) return;
        clock = true;
        requestLayout();
    }

    private String time() {
        return android.text.format.DateFormat.getTimeFormat(getContext()).format(new java.util.Date());
    }

    private String pct() {
        return s.batteryPct + "%";
    }

    /** Widths of the items in order, in screen px. */
    private int[] items() {
        int a = Look.art;
        int cell = ICON_SCALE * a;
        int[] w = new int[9 + Glyphs.ORDER.length];
        int n = 0;
        for (String k : Glyphs.ORDER) if (shows(k)) w[n++] = Pix.gridW(Glyphs.BY_SLOT.get(k)) * cell;
        if (s.headset) w[n++] = Pix.gridW(HEADSET) * cell;
        String[] ring = ringGlyph();
        if (ring != null) w[n++] = Pix.gridW(ring) * cell;
        if (s.alarmSet) w[n++] = Pix.gridW(ALARM) * cell;
        if (s.dnd) w[n++] = Pix.gridW(DND) * cell;
        w[n++] = s.airplane ? Pix.gridW(PLANE) * cell : 16 * a;
        if (s.wifiLevel >= 0) w[n++] = Pix.gridW(WIFI) * cell;
        w[n++] = 28 * a;
        w[n++] = (int) Math.ceil(text.measureText(pct()));
        if (clock) w[n++] = gap + (int) Math.ceil(text.measureText(time()));
        int[] out = new int[n];
        System.arraycopy(w, 0, out, 0, n);
        return out;
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int[] it = items();
        int w = pad + gap * (it.length - 1); // the row's TrayBox draws the box; pad on the right only
        for (int x : it) w += x;
        setMeasuredDimension(w, getDefaultSize(Look.px(30), hSpec));
    }

    @Override
    protected void onDraw(Canvas c) {
        int a = Look.art;
        float cell = ICON_SCALE * a;
        int h = getHeight();
        float cy = TrayBox.top(h) + TrayBox.height(h) / 2f;
        float x = 0;
        int ink = Look.ink;
        for (String k : Glyphs.ORDER) {
            if (!shows(k)) continue;
            String[] g = Glyphs.BY_SLOT.get(k);
            Pix.grid(c, p, g, x, Math.round(cy - g.length * cell / 2), cell, ink, ink, null);
            x += Pix.gridW(g) * cell + gap;
        }
        if (s.headset) {
            Pix.grid(c, p, HEADSET, x, Math.round(cy - HEADSET.length * cell / 2), cell, ink, ink, null);
            x += Pix.gridW(HEADSET) * cell + gap;
        }
        String[] ring = ringGlyph();
        if (ring != null) {
            Pix.grid(c, p, ring, x, Math.round(cy - ring.length * cell / 2), cell, ink, ink, null);
            x += Pix.gridW(ring) * cell + gap;
        }
        if (s.alarmSet) {
            Pix.grid(c, p, ALARM, x, Math.round(cy - ALARM.length * cell / 2), cell, ink, ink, null);
            x += Pix.gridW(ALARM) * cell + gap;
        }
        if (s.dnd) {
            Pix.grid(c, p, DND, x, Math.round(cy - DND.length * cell / 2), cell, ink, ink, null);
            x += Pix.gridW(DND) * cell + gap;
        }
        if (s.airplane) {
            Pix.grid(c, p, PLANE, x, Math.round(cy - PLANE.length * cell / 2), cell, ink, ink, null);
            x += Pix.gridW(PLANE) * cell + gap;
        } else {
            cellBars(c, x, Math.round(cy - 7 * a), a);
            x += 16 * a + gap;
        }
        if (s.wifiLevel >= 0) {
            Pix.grid(c, p, WIFI, x, Math.round(cy - WIFI.length * cell / 2), cell, ink, Look.bevel,
                    new UpTo(s.wifiLevel));
            x += Pix.gridW(WIFI) * cell + gap;
        }
        battery(c, x, Math.round(cy - 7 * a), a);
        x += 28 * a + gap;
        String t = pct();
        text.setColor(ink);
        text.getTextBounds("0", 0, 1, bounds);
        c.drawText(t, x, Math.round(cy + bounds.height() / 2f), text);
        if (clock) {
            x += text.measureText(t) + 2 * gap;
            c.drawText(time(), x, Math.round(cy + bounds.height() / 2f), text);
            long now = System.currentTimeMillis();
            removeCallbacks(tick);
            postDelayed(tick, 60_000 - now % 60_000 + 50);
        }
    }

    /** Four rising bars; dim above the level. All dim with an x when there is no SIM or no service. */
    private void cellBars(Canvas c, float x0, float y0, int a) {
        boolean sim = s.simPresent && s.inService;
        float h0 = 14 * a;
        for (int i = 0; i < 4; i++) {
            int barH = (int) (4f + i * 3.33f) * a;
            Pix.rect(c, p, sim && s.cellLevel > i ? Look.ink : Look.bevel, x0 + i * 4 * a, y0 + h0 - barH, 3 * a, barH);
        }
        if (!sim) {
            for (int k = 0; k < 3; k++) {
                Pix.rect(c, p, Look.ink, x0 + k * 2 * a, y0 + k * 2 * a, 2 * a, 2 * a);
                Pix.rect(c, p, Look.ink, x0 + (2 - k) * 2 * a, y0 + k * 2 * a, 2 * a, 2 * a);
            }
        }
    }

    /** 24x14 body with a 2 px outline, 2x6 nub; the fill follows the level. */
    private void battery(Canvas c, float x, float y, int a) {
        int ink = Look.ink;
        Pix.rect(c, p, ink, x, y, 24 * a, 2 * a);
        Pix.rect(c, p, ink, x, y + 12 * a, 24 * a, 2 * a);
        Pix.rect(c, p, ink, x, y, 2 * a, 14 * a);
        Pix.rect(c, p, ink, x + 22 * a, y, 2 * a, 14 * a);
        Pix.rect(c, p, ink, x + 24 * a, y + 4 * a, 2 * a, 6 * a);
        int pct = Math.max(0, Math.min(100, s.batteryPct));
        float fillW = Math.max((int) (18f * pct / 100f), pct > 0 ? 2 : 0) * a;
        int fill = s.charging ? Look.charge : pct <= 15 ? Look.low : ink;
        Pix.rect(c, p, fill, x + 3 * a, y + 3 * a, fillW, 8 * a);
    }

    // Named classes: d8 (build-tools 34) crashes on some anonymous classes here.
    static final class Refresh implements Runnable {
        private final View v;

        Refresh(View v) {
            this.v = v;
        }

        @Override
        public void run() {
            v.requestLayout();
            v.invalidate();
        }
    }

    static final class UpTo implements Pix.Lit {
        private final int level;

        UpTo(int level) {
            this.level = level;
        }

        @Override
        public boolean lit(int d) {
            return d <= level;
        }
    }
}
