package com.kawaii95.systembar;

import android.content.Context;
import android.database.ContentObserver;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;

import java.lang.ref.WeakReference;
import java.util.ArrayList;

import de.robv.android.xposed.XposedBridge;

/**
 * The theme colours (from app/.../theme/K95Theme.kt) and the VT323 font.
 *
 * The theme lives in Settings.Global "kawaii95_systembar": camp, girly or off. The Magisk
 * Action button writes it. camp and girly switch live; off takes effect when SystemUI restarts
 * (the Action script restarts it).
 */
final class Look {
    static final String KEY = "kawaii95_systembar";
    static final String MODULE = "com.kawaii95.systembar";
    static final int WHITE = 0xFFFFFFFF;

    // Cozy Camp / Retro Girly: ink, ground, bevel, bar1Shade (charging), bar2Shade (low), accent
    private static final int[] CAMP = {0xFF4A3426, 0xFFFBF5E8, 0xFFC9B596, 0xFF8EA466, 0xFFC97A5C, 0xFFC97A5C};
    private static final int[] GIRLY = {0xFF5B3A7A, 0xFFFFF3F8, 0xFFD9B8E6, 0xFFD9739E, 0xFF9A7DD8, 0xFFD9739E};

    // The shade's extra colours: dots, bar1, bar2, bar3
    private static final int[] CAMP_SHADE = {0xFFE6D9BE, 0xFFB9CC92, 0xFFF2A88E, 0xFFF2D27A};
    private static final int[] GIRLY_SHADE = {0xFFF5D3E4, 0xFFF7A8C8, 0xFFC9B3F5, 0xFFFFD6E7};

    static int ink = CAMP[0], ground = CAMP[1], bevel = CAMP[2], charge = CAMP[3], low = CAMP[4], accent = CAMP[5];
    static int dots = CAMP_SHADE[0], bar1 = CAMP_SHADE[1], bar2 = CAMP_SHADE[2], bar3 = CAMP_SHADE[3];
    static Typeface numbers = Typeface.MONOSPACE;
    /** DotGothic16 (body text) and Pixelify Sans SemiBold (window titles), like the launcher. */
    static Typeface body = Typeface.DEFAULT, title = Typeface.DEFAULT;
    /** True once read and not "off" (read when the status bar inflates); until then every hook stays stock. */
    static boolean on = false;
    /** Design px to screen px (the designs are 480 px wide), and the whole-number pixel-art scale. */
    static float ui = 1f;
    static int art = 1;

    private static boolean ready;
    private static Context app;

    /** SystemUI's own context (its resources resolve its ids), or null before init. */
    static Context app() {
        return app;
    }
    private static final ArrayList<WeakReference<View>> views = new ArrayList<>();
    private static final ArrayList<Runnable> listeners = new ArrayList<>();

    static void init(Context c) {
        if (ready) return;
        ready = true;
        app = c.getApplicationContext() != null ? c.getApplicationContext() : c;
        int w = Math.min(app.getResources().getDisplayMetrics().widthPixels,
                app.getResources().getDisplayMetrics().heightPixels);
        ui = w / 480f;
        art = Math.max(1, Math.round(ui));
        try {
            Context mod = app.createPackageContext(MODULE, Context.CONTEXT_IGNORE_SECURITY);
            numbers = Typeface.createFromAsset(mod.getAssets(), "vt323.ttf");
            body = Typeface.createFromAsset(mod.getAssets(), "dotgothic16.ttf");
            title = Typeface.createFromAsset(mod.getAssets(), "pixelify_sans_semibold.ttf");
        } catch (Throwable t) {
            XposedBridge.log("k95bar: no VT323 (" + t + ")");
        }
        String t = read();
        on = !"off".equals(t);
        apply(t);
        app.getContentResolver().registerContentObserver(Settings.Global.getUriFor(KEY), false,
                new Observer(new Handler(Looper.getMainLooper())));
    }

    /**
     * Crash-loop guard. SystemUI restarts itself when it crashes; if it starts 4 times within a
     * minute, set the theme to "off" so it comes back stock (Action turns it on again).
     * Returns false when the hook should stay out of the way.
     */
    static boolean crashGuard(Context c) {
        try {
            android.content.ContentResolver r = c.getContentResolver();
            if ("off".equals(Settings.Global.getString(r, KEY))) return false;
            long now = System.currentTimeMillis();
            long first = 0;
            int n = 0;
            String v = Settings.Global.getString(r, KEY + "_starts");
            if (v != null && v.contains(",")) {
                n = Integer.parseInt(v.substring(0, v.indexOf(',')));
                first = Long.parseLong(v.substring(v.indexOf(',') + 1));
            }
            if (now - first > 60_000L || now < first) {
                n = 0;
                first = now;
            }
            n++;
            Settings.Global.putString(r, KEY + "_starts", n + "," + first);
            if (n >= 4) {
                Settings.Global.putString(r, KEY, "off");
                XposedBridge.log("k95bar: SystemUI started " + n + " times in a minute; turned the theme off");
                return false;
            }
        } catch (Throwable t) {
            XposedBridge.log(t);
        }
        return true;
    }

    static int px(int designPx) {
        return Math.max(1, Math.round(designPx * ui));
    }

    private static String read() {
        String t = Settings.Global.getString(app.getContentResolver(), KEY);
        return t == null ? "camp" : t;
    }

    private static void apply(String t) {
        int[] c = "girly".equals(t) ? GIRLY : CAMP;
        ink = c[0]; ground = c[1]; bevel = c[2]; charge = c[3]; low = c[4]; accent = c[5];
        int[] s = "girly".equals(t) ? GIRLY_SHADE : CAMP_SHADE;
        dots = s[0]; bar1 = s[1]; bar2 = s[2]; bar3 = s[3];
    }

    /** Views to redraw when the theme changes. */
    static void track(View v) {
        views.add(new WeakReference<>(v));
    }

    static void onChange(Runnable r) {
        listeners.add(r);
    }

    static final class Observer extends ContentObserver {
        Observer(Handler h) {
            super(h);
        }

        @Override
        public void onChange(boolean selfChange) {
            try {
                apply(read());
                for (int i = views.size() - 1; i >= 0; i--) {
                    View v = views.get(i).get();
                    if (v == null) views.remove(i);
                    else v.invalidate();
                }
                for (Runnable r : listeners) r.run();
            } catch (Throwable t) {
                XposedBridge.log(t);
            }
        }
    }

    private Look() {}
}
