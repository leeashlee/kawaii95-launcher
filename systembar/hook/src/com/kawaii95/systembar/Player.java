package com.kawaii95.systembar;

import android.app.PendingIntent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.View;

import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * music.exe's player, drawn in place of SystemUI's own inside its player view (so it moves
 * with SystemUI's animations), laid out like the outer screen's: a pixelated cover in a box,
 * title and artist beside it, "1:12 [=====    ] -2:28" under them, then prev / play / next.
 * Song, cover, position and the buttons go through the song's own media session.
 */
final class Player extends MediaController.Callback implements Runnable {
    static final Map<View, Player> players = new WeakHashMap<>();

    static Player get(View v) {
        return players.get(v);
    }

    static Player of(View v) {
        Player p = players.get(v);
        if (p == null) {
            p = new Player(v);
            players.put(v, p);
        }
        return p;
    }

    /** Covers are cut to ART x ART, then drawn with whole-pixel blocks, as on the outer screen. */
    private static final int ART = 32;
    private static final String[] BUTTONS = {"prev", "play", "next"};

    private final java.lang.ref.WeakReference<View> view;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Paint p = new Paint();
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint art = new Paint();
    private final GlyphDrawable[] glyphs = new GlyphDrawable[3];
    private final ButtonBox[] boxes = new ButtonBox[3];
    private final Rect[] hit = {new Rect(), new Rect(), new Rect()};
    private final Rect barHit = new Rect();
    private final Rect dst = new Rect();
    private int pressed = -1;
    /** Where the finger went down, and whether it has since moved too far to be a tap. */
    private float downX, downY;
    private boolean dragged;

    private MediaController mc;
    private CharSequence song, artist, app;
    private PendingIntent click;
    private Bitmap cover;
    private Object coverFrom;

    private Player(View v) {
        view = new java.lang.ref.WeakReference<>(v);
        art.setFilterBitmap(false);
        for (int i = 0; i < 3; i++) {
            boxes[i] = new ButtonBox();
            glyphs[i] = new GlyphDrawable(QsGlyphs.BY_NAME.get(BUTTONS[i]), 14);
        }
        boxes[1].primary = true;
    }

    /** From MediaControlPanel.bindPlayer's MediaData. */
    void bind(Object data) throws Exception {
        song = (CharSequence) call(data, "getSong");
        artist = (CharSequence) call(data, "getArtist");
        app = (CharSequence) call(data, "getApp");
        click = (PendingIntent) call(data, "getClickIntent");
        MediaSession.Token token = (MediaSession.Token) call(data, "getToken");
        View v = view.get();
        if (token == null || v == null) {
            setController(null);
            return;
        }
        if (mc == null || !mc.getSessionToken().equals(token)) setController(new MediaController(v.getContext(), token));
        loadCover(mc.getMetadata());
    }

    private static Object call(Object o, String name) throws Exception {
        return o.getClass().getMethod(name).invoke(o);
    }

    private void setController(MediaController c) {
        if (mc != null) mc.unregisterCallback(this);
        mc = c;
        if (mc != null) mc.registerCallback(this, h);
        loadCover(mc == null ? null : mc.getMetadata());
        redraw();
    }

    @Override
    public void onMetadataChanged(MediaMetadata md) {
        if (md != null) {
            CharSequence t = md.getText(MediaMetadata.METADATA_KEY_TITLE);
            CharSequence a = md.getText(MediaMetadata.METADATA_KEY_ARTIST);
            if (t != null) song = t;
            if (a != null) artist = a;
        }
        loadCover(md);
        redraw();
    }

    @Override
    public void onPlaybackStateChanged(PlaybackState state) {
        redraw();
    }

    @Override
    public void onSessionDestroyed() {
        setController(null);
    }

    /** Ticks once a second while playing and on screen. */
    @Override
    public void run() {
        redraw();
    }

    private void redraw() {
        View v = view.get();
        if (v != null) v.invalidate();
    }

    // --- cover -----------------------------------------------------------------------------

    private void loadCover(MediaMetadata md) {
        Bitmap b = null;
        if (md != null) {
            b = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
            if (b == null) b = md.getBitmap(MediaMetadata.METADATA_KEY_ART);
        }
        if (b == coverFrom) return;
        coverFrom = b;
        cover = b == null ? null : pixelate(b);
    }

    /** Centre square -> ART px, averaged in halving steps (as the outer screen does). */
    private static Bitmap pixelate(Bitmap src) {
        int s = Math.min(src.getWidth(), src.getHeight());
        Bitmap b = Bitmap.createBitmap(src, (src.getWidth() - s) / 2, (src.getHeight() - s) / 2, s, s);
        while (b.getWidth() / 2 >= ART) b = Bitmap.createScaledBitmap(b, b.getWidth() / 2, b.getWidth() / 2, true);
        if (b.getWidth() != ART) b = Bitmap.createScaledBitmap(b, ART, ART, true);
        return b;
    }

    // --- state -----------------------------------------------------------------------------

    private boolean playing() {
        PlaybackState ps = mc == null ? null : mc.getPlaybackState();
        if (ps == null) return false;
        int st = ps.getState();
        return st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_BUFFERING;
    }

    /** {position, duration} in ms, or null when there's no length (radio, streams). */
    private long[] position() {
        if (mc == null) return null;
        MediaMetadata md = mc.getMetadata();
        PlaybackState ps = mc.getPlaybackState();
        long dur = md == null ? 0 : md.getLong(MediaMetadata.METADATA_KEY_DURATION);
        if (ps == null || dur <= 0 || ps.getPosition() == PlaybackState.PLAYBACK_POSITION_UNKNOWN) return null;
        long pos = ps.getPosition();
        if (ps.getState() == PlaybackState.STATE_PLAYING) {
            pos += (long) ((SystemClock.elapsedRealtime() - ps.getLastPositionUpdateTime()) * ps.getPlaybackSpeed());
        }
        return new long[]{Math.max(0, Math.min(dur, pos)), dur};
    }

    private static String clock(long ms) {
        long s = ms / 1000;
        return s >= 3600
                ? String.format(Locale.US, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
                : String.format(Locale.US, "%d:%02d", s / 60, s % 60);
    }

    // --- drawing ---------------------------------------------------------------------------

    void draw(Canvas c) {
        View v = view.get();
        if (v == null) return;
        int w = v.getWidth(), hgt = v.getHeight();
        // The quick panel's player is collapsed (shorter): cover and song on top, then the
        // buttons with the time beside them, so the inbox still fits under it.
        boolean compact = hgt < Look.px(200);
        int pad = Look.px(10), artBox = Look.px((compact ? 2 : 3) * ART + 4), line = Look.px(2);
        int timeH = Look.px(26), btn = Look.px(compact ? 56 : 64), gap = Look.px(compact ? 8 : 12);
        int content = compact ? artBox + gap + btn : artBox + gap + timeH + gap + btn;
        int y0 = Math.max(Look.px(4), (hgt - content) / 2);
        int x0 = pad;

        // Cover: ink box, bar3 inside, the pixelated cover (or the music glyph) in whole-pixel blocks.
        Pix.rect(c, p, Look.ink, x0, y0, artBox, artBox);
        Pix.rect(c, p, Look.bar3, x0 + line, y0 + line, artBox - 2 * line, artBox - 2 * line);
        int inner = artBox - 2 * line;
        if (cover != null) {
            int block = Math.max(1, inner / ART), side = block * ART;
            int ax = x0 + line + (inner - side) / 2, ay = y0 + line + (inner - side) / 2;
            dst.set(ax, ay, ax + side, ay + side);
            c.drawBitmap(cover, null, dst, art);
        } else {
            String[] g = QsGlyphs.BY_NAME.get("music");
            int cell = Math.max(1, inner / (g.length + 6));
            int gw = g[0].length() * cell, gh = g.length * cell;
            Pix.grid(c, p, g, x0 + line + (inner - gw) / 2f, y0 + line + (inner - gh) / 2f, cell, Look.ink, Look.ink, null);
        }

        // Title, artist, player name beside it.
        int tx = x0 + artBox + Look.px(14), tw = w - pad - tx;
        text.setColor(Look.ink);
        text.setAlpha(255);
        text.setTypeface(Look.title);
        text.setTextSize(Look.px(28));
        drawText(c, song == null ? "" : song, tx, y0 + Look.px(compact ? 28 : 30), tw);
        text.setTypeface(Look.body);
        text.setTextSize(Look.px(20));
        text.setAlpha(204);
        drawText(c, artist == null ? "" : artist, tx, y0 + Look.px(compact ? 56 : 60), tw);
        if (!compact) {
            text.setTextSize(Look.px(16));
            text.setAlpha(150);
            drawText(c, app == null ? "" : app, tx, y0 + artBox - Look.px(4), tw);
        }
        text.setAlpha(255);

        // Buttons: centred under the time row; compact, at the left with the time beside them.
        int bw = Look.px(compact ? 64 : 84), bgap = Look.px(compact ? 6 : 8);
        int total = 3 * bw + 2 * bgap;
        int by = compact ? y0 + artBox + gap : y0 + artBox + gap + timeH + gap;
        int bx = compact ? x0 : (w - total) / 2;

        // 1:12 [=====    ] -2:28
        int ty = compact ? by + (btn - timeH) / 2 : y0 + artBox + gap;
        int tl = compact ? bx + total + Look.px(12) : x0;
        long[] pos = position();
        barHit.setEmpty();
        if (pos != null) {
            text.setTypeface(Look.numbers);
            text.setTextSize(Look.px(26));
            String el = clock(pos[0]), re = "-" + clock(pos[1] - pos[0]);
            float base = ty + timeH - Look.px(6);
            c.drawText(el, tl, base, text);
            float rw = text.measureText(re);
            c.drawText(re, w - pad - rw, base, text);
            int sx = Math.round(tl + text.measureText(el) + Look.px(8));
            int sw = Math.round(w - pad - rw - Look.px(8)) - sx;
            int sh = Look.px(12), sy = ty + (timeH - sh) / 2;
            if (sw > Look.px(16)) {
                Pix.box(c, p, sx, sy, sw, sh, Look.ground, Look.ink, 0, true, line, 0);
                int fill = (int) ((sw - 2 * line) * pos[0] / Math.max(1, pos[1]));
                if (fill > 0) Pix.rect(c, p, Look.bar1, sx + line, sy + line, fill, sh - 2 * line);
                barHit.set(sx, ty, sx + sw, ty + timeH);
            }
        }

        // prev / play-pause / next
        glyphs[1] = playing()
                ? swap(glyphs[1], "pause")
                : swap(glyphs[1], "play");
        for (int i = 0; i < 3; i++) {
            int x = bx + i * (bw + bgap);
            hit[i].set(x, by, x + bw, by + btn);
            boxes[i].pressed = pressed == i;
            boxes[i].setBounds(hit[i]);
            boxes[i].draw(c);
            int gs = Look.px(compact ? 24 : 28);
            int off = boxes[i].pressed ? Look.px(2) : 0;
            glyphs[i].setBounds(hit[i].centerX() - gs / 2 + off, hit[i].centerY() - gs / 2 + off,
                    hit[i].centerX() + gs / 2 + off, hit[i].centerY() + gs / 2 + off);
            glyphs[i].draw(c);
        }

        h.removeCallbacks(this);
        if (playing() && v.isShown()) {
            long ms = pos == null ? 1000 : 1000 - pos[0] % 1000 + 20;
            h.postDelayed(this, ms);
        }
    }

    private GlyphDrawable swap(GlyphDrawable g, String name) {
        String[] grid = QsGlyphs.BY_NAME.get(name);
        return g.grid() == grid ? g : new GlyphDrawable(grid, 14);
    }

    private void drawText(Canvas c, CharSequence s, float x, float y, int width) {
        if (width <= 0) return;
        CharSequence t = TextUtils.ellipsize(s, new android.text.TextPaint(text), width, TextUtils.TruncateAt.END);
        c.drawText(t, 0, t.length(), x, y, text);
    }

    // --- touch -----------------------------------------------------------------------------

    boolean touch(MotionEvent e) {
        int x = (int) e.getX(), y = (int) e.getY();
        int at = -1;
        for (int i = 0; i < 3; i++) if (hit[i].contains(x, y)) at = i;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                dragged = false;
                pressed = at;
                redraw();
                return true;
            case MotionEvent.ACTION_MOVE:
                View v = view.get();
                int slop = v == null ? 16 : android.view.ViewConfiguration.get(v.getContext()).getScaledTouchSlop();
                if (Math.abs(e.getX() - downX) > slop || Math.abs(e.getY() - downY) > slop) dragged = true;
                if (pressed >= 0 && (dragged || at != pressed)) {
                    pressed = -1;
                    redraw();
                }
                return true;
            case MotionEvent.ACTION_UP:
                int was = pressed;
                pressed = -1;
                redraw();
                if (dragged) return true; // a drag, not a tap
                if (was >= 0 && was == at) press(was);
                else if (barHit.contains(x, y)) seek(x);
                else if (at < 0 && click != null) {
                    try {
                        click.send();
                    } catch (Throwable t) {
                        Shade.log(t);
                    }
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                pressed = -1;
                redraw();
                return true;
            default:
                return true;
        }
    }

    private void press(int i) {
        if (mc == null) return;
        MediaController.TransportControls t = mc.getTransportControls();
        if (i == 0) t.skipToPrevious();
        else if (i == 2) t.skipToNext();
        else if (playing()) t.pause();
        else t.play();
        View v = view.get();
        if (v != null) v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
    }

    private void seek(int x) {
        long[] pos = position();
        if (pos == null || barHit.width() <= 0) return;
        float f = Math.max(0f, Math.min(1f, (x - barHit.left) / (float) barHit.width()));
        mc.getTransportControls().seekTo((long) (pos[1] * f));
    }
}
