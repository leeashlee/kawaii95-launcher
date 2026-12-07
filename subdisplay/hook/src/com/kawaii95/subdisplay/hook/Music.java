package com.kawaii95.subdisplay.hook;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Locale;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * The iPod bits of the outer screen's music mode: "1:23 [=====    ] -2:10" and pixel album art.
 * All on the main thread. Ticks once a second only while a song plays.
 */
final class Music extends MediaController.Callback implements Runnable {
    private static Music sInstance;

    static Music get() {
        if (sInstance == null) sInstance = new Music();
        return sInstance;
    }

    /** Cover art is cut to ART x ART, then doubled: the overlay's art slot is 2*ART device px. */
    private static final int ART = 32;

    private final Handler h = new Handler(Looper.getMainLooper());
    private Context app;
    private View times;
    private ProgressBar bar;
    private TextView elapsed, remain;
    private ImageView art;
    private MediaController mc;
    private Drawable cover;     // pixelated album art, or null
    private Drawable oemIcon;   // what the OEM last put on music_icon (the player's app icon)
    private boolean settingArt;

    /** MainActivity.onCreate done: the overlay's layout is inflated. */
    void attach(Activity a) {
        app = a.getApplicationContext();
        View root = a.getWindow().getDecorView();
        times = root.findViewWithTag("k95_times");
        if (times == null) {   // overlay not enabled: stock layout, leave it alone
            XposedBridge.log("k95: no k95_times view, overlay off?");
            return;
        }
        bar = (ProgressBar) root.findViewWithTag("k95_progress");
        elapsed = (TextView) root.findViewWithTag("k95_elapsed");
        remain = (TextView) root.findViewWithTag("k95_remain");
        int id = a.getResources().getIdentifier("music_icon", "id", Hook.TARGET);
        art = id != 0 ? (ImageView) root.findViewById(id) : null;

        // song names (SimpleMarqueeView) always paint with the system font; give them the
        // overlay's DotGothic16, taken from the app-name label the overlay styled with it
        View col = root.findViewWithTag("k95_music_text");
        if (col instanceof ViewGroup && ((ViewGroup) col).getChildAt(0) instanceof TextView) {
            Typeface tf = ((TextView) ((ViewGroup) col).getChildAt(0)).getTypeface();
            if (tf != null) setMarqueeFont(root, tf);
        }
        h.post(this::refresh);
    }

    /** The OEM read this session for title/artist; we follow it for time and art. */
    void onToken(MediaSession.Token token) {
        h.post(() -> {
            if (app == null) return;
            if (mc != null && mc.getSessionToken().equals(token)) {
                refresh();
                return;
            }
            if (mc != null) mc.unregisterCallback(this);
            mc = new MediaController(app, token);
            mc.registerCallback(this, h);
            loadCover(mc.getMetadata());
            refresh();
        });
    }

    @Override
    public void onMetadataChanged(MediaMetadata md) {
        loadCover(md);
        refresh();
    }

    @Override
    public void onPlaybackStateChanged(PlaybackState state) {
        refresh();
    }

    @Override
    public void onSessionDestroyed() {
        if (mc != null) mc.unregisterCallback(this);
        mc = null;
        loadCover(null);
        refresh();
    }

    @Override
    public void run() {
        refresh();
    }

    private void refresh() {
        h.removeCallbacks(this);
        if (times == null) return;
        MediaMetadata md = mc != null ? mc.getMetadata() : null;
        PlaybackState ps = mc != null ? mc.getPlaybackState() : null;
        long dur = md != null ? md.getLong(MediaMetadata.METADATA_KEY_DURATION) : 0;
        if (ps == null || dur <= 0 || ps.getPosition() == PlaybackState.PLAYBACK_POSITION_UNKNOWN) {
            times.setVisibility(View.GONE);   // radio, streams: no length to show
            return;
        }
        boolean playing = ps.getState() == PlaybackState.STATE_PLAYING;
        long pos = ps.getPosition();
        if (playing) {
            pos += (long) ((SystemClock.elapsedRealtime() - ps.getLastPositionUpdateTime()) * ps.getPlaybackSpeed());
        }
        pos = Math.max(0, Math.min(dur, pos));
        times.setVisibility(View.VISIBLE);
        bar.setProgress((int) (pos * bar.getMax() / dur));
        elapsed.setText(clock(pos));
        remain.setText("-" + clock(dur - pos));
        if (playing) h.postDelayed(this, 1000 - pos % 1000 + 20);   // next whole second
    }

    private static String clock(long ms) {
        long s = ms / 1000;
        return s >= 3600
                ? String.format(Locale.US, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
                : String.format(Locale.US, "%d:%02d", s / 60, s % 60);
    }

    // ---- album art ----

    private void loadCover(MediaMetadata md) {
        Bitmap b = null;
        if (md != null) {
            b = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
            if (b == null) b = md.getBitmap(MediaMetadata.METADATA_KEY_ART);
            if (b == null) b = md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
        }
        cover = b != null && app != null ? new BitmapDrawable(app.getResources(), pixelate(b)) : null;
        if (art != null) {
            settingArt = true;
            try {
                art.setImageDrawable(cover != null ? cover : oemIcon);
            } finally {
                settingArt = false;
            }
        }
    }

    /** Centre square -> ART px (averaged, in halving steps) -> doubled with hard edges. */
    private static Bitmap pixelate(Bitmap src) {
        int side = Math.min(src.getWidth(), src.getHeight());
        Bitmap b = Bitmap.createBitmap(src, (src.getWidth() - side) / 2, (src.getHeight() - side) / 2, side, side);
        while (b.getWidth() / 2 >= ART) b = Bitmap.createScaledBitmap(b, b.getWidth() / 2, b.getWidth() / 2, true);
        if (b.getWidth() != ART) b = Bitmap.createScaledBitmap(b, ART, ART, true);
        return Bitmap.createScaledBitmap(b, ART * 2, ART * 2, false);
    }

    /** ImageView.setImageDrawable, before: on music_icon, remember the OEM's icon, show the cover. */
    void filterIcon(XC_MethodHook.MethodHookParam p) {
        if (art == null || p.thisObject != art || settingArt) return;
        oemIcon = (Drawable) p.args[0];
        if (cover != null) p.args[0] = cover;
    }

    // ---- font ----

    private static void setMarqueeFont(View v, Typeface tf) {
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) setMarqueeFont(g.getChildAt(i), tf);
        } else if (v.getClass().getName().endsWith(".SimpleMarqueeView")) {
            try {
                for (Field f : v.getClass().getDeclaredFields()) {   // the typeface its paint is built from
                    if (f.getType() == Typeface.class) {
                        f.setAccessible(true);
                        f.set(v, tf);
                    }
                }
                Method gp = v.getClass().getDeclaredMethod("getTextPaint");   // lazy; may exist already
                gp.setAccessible(true);
                ((Paint) gp.invoke(v)).setTypeface(tf);
                v.requestLayout();
                v.invalidate();
            } catch (Throwable t) {
                XposedBridge.log("k95: marquee font: " + t);
            }
        }
    }
}
