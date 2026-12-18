package com.kawaii95.systembar;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/**
 * clock.exe in the opened settings view, after Win95's Date/Time window: the time with seconds in
 * big VT323, the full date under it, and a dotted analog clock face with pixel hands on the right.
 * Drawn by Shade.OnQsDraw under settings.exe (and music.exe); it ticks while it's on screen.
 */
final class ClockWindow {
    static final WindowBox win = new WindowBox("\u2665 clock.exe", 1);
    /** Content height under the title bar, design px. */
    static final int BODY = 128;
    private static final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint px = new Paint();
    private static final android.graphics.Rect tb = new android.graphics.Rect();
    private static java.lang.ref.WeakReference<View> ticking;
    private static final Runnable tick = () -> {
        View v = ticking == null ? null : ticking.get();
        if (v != null) v.invalidate();
    };

    private ClockWindow() {}

    /** The whole window's height (border, title, body, shadow), screen px. */
    static int height() {
        return Look.px(2 + WindowBox.TITLE + BODY + 2 + WindowBox.SHADOW);
    }

    /** Draws the window with its top at {@code top}; schedules the next second's redraw. */
    static void draw(Canvas c, View owner, int left, int top, int right) {
        win.owner = owner;
        win.setBounds(left, top, right, top + height());
        win.draw(c);
        int line = Look.px(2), pad = Look.px(16);
        int x0 = left + line + pad, y0 = top + line + Look.px(WindowBox.TITLE) + line;
        int x1 = right - Look.px(WindowBox.SHADOW) - line - pad, y1 = y0 + Look.px(BODY);

        java.util.Calendar now = java.util.Calendar.getInstance();
        android.content.Context ctx = owner.getContext();
        boolean h24 = android.text.format.DateFormat.is24HourFormat(ctx);
        String time = android.text.format.DateFormat.format(h24 ? "H:mm:ss" : "h:mm:ss", now).toString();
        String date = android.text.format.DateFormat.format(android.text.format.DateFormat.getBestDateTimePattern(
                java.util.Locale.getDefault(), "EEEEMMMMdyyyy"), now).toString();

        // Analog face on the right, as tall as the body allows.
        int d = Look.px(BODY - 20);
        int cx = x1 - d / 2, cy = (y0 + y1) / 2;
        face(c, cx, cy, d / 2, now);

        // Time and date on the left.
        text.setColor(Look.ink);
        // The biggest VT323 size (up to 80 px) that fits left of the face.
        float maxW = cx - d / 2f - Look.px(12) - x0;
        text.setTypeface(Look.numbers);
        text.setTextSize(Look.px(80));
        float timeSize = Math.min(Look.px(80), Look.px(80) * maxW / Math.max(1f, text.measureText(time)));
        text.setTextSize(timeSize);
        text.getTextBounds("0", 0, 1, tb);
        int timeH = tb.height();
        text.setTypeface(Look.body);
        text.setTextSize(Look.px(22));
        if (text.measureText(date) > maxW) text.setTextSize(Look.px(22) * maxW / text.measureText(date));
        Paint.FontMetrics fm = text.getFontMetrics();
        int dateH = Math.round(fm.descent - fm.ascent), gap = Look.px(12);
        int blockTop = cy - (timeH + gap + dateH) / 2;
        c.drawText(date, x0, blockTop + timeH + gap - fm.ascent, text);
        text.setTypeface(Look.numbers);
        text.setTextSize(timeSize);
        c.drawText(time, x0, blockTop + timeH, text);

        ticking = new java.lang.ref.WeakReference<>(owner);
        owner.removeCallbacks(tick);
        owner.postDelayed(tick, 1000 - System.currentTimeMillis() % 1000 + 20);
    }

    /** Dotted ring (big squares at the hours), then the hour, minute and second hands in pixel cells. */
    private static void face(Canvas c, int cx, int cy, int r, java.util.Calendar now) {
        px.setAntiAlias(false);
        int s = Look.px(2), big = Look.px(4);
        for (int i = 0; i < 60; i++) {
            double a = Math.PI * 2 * i / 60;
            int x = (int) Math.round(cx + Math.sin(a) * (r - big)), y = (int) Math.round(cy - Math.cos(a) * (r - big));
            boolean hour = i % 5 == 0;
            int k = hour ? big : s;
            px.setColor(hour ? Look.ink : Look.bevel);
            c.drawRect(x - k / 2, y - k / 2, x - k / 2 + k, y - k / 2 + k, px);
        }
        float sec = now.get(java.util.Calendar.SECOND);
        float min = now.get(java.util.Calendar.MINUTE) + sec / 60f;
        float hr = now.get(java.util.Calendar.HOUR) + min / 60f;
        hand(c, cx, cy, hr / 12f, r * 0.5f, Look.px(4), Look.ink);
        hand(c, cx, cy, min / 60f, r * 0.75f, Look.px(4), Look.ink);
        hand(c, cx, cy, sec / 60f, r * 0.8f, Look.px(2), Look.accent);
        px.setColor(Look.ink);
        c.drawRect(cx - Look.px(3), cy - Look.px(3), cx + Look.px(3), cy + Look.px(3), px);
    }

    /** A hand as square cells stepped along its line, so it stays pixel art at any angle. */
    private static void hand(Canvas c, int cx, int cy, float turn, float len, int w, int color) {
        px.setColor(color);
        double a = Math.PI * 2 * turn;
        float dx = (float) Math.sin(a), dy = (float) -Math.cos(a);
        int step = Look.px(2);
        for (float t = 0; t <= len; t += step) {
            int x = Math.round((cx + dx * t) / step) * step, y = Math.round((cy + dy * t) / step) * step;
            c.drawRect(x - w / 2f, y - w / 2f, x + w / 2f, y + w / 2f, px);
        }
    }
}
