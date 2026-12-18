package com.kawaii95.systembar;

import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import de.robv.android.xposed.XC_MethodHook;

/**
 * music.exe: SystemUI's media player in a window of its own between settings.exe and the inbox.
 * QS keeps its player; we move it down to leave room for the window's title bar, take it out of
 * settings.exe's bounds, drop the album-art card and colour scheme, and give it pixel buttons,
 * fonts and the design's progress bar.
 */
final class Music {
    private Music() {}

    static final String P = Hook.P;
    private static final String PANEL = P + "media.controls.ui.MediaControlPanel";
    /** Space between settings.exe's bottom edge and music.exe's title bar; and inside music.exe. */
    static final int BETWEEN = 14, INSET = 8;

    static final boolean DEBUG = false;
    static long lastLog;
    static final WindowBox win = new WindowBox("music.exe", 3);

    static {
        win.icon = QsGlyphs.BY_NAME.get("music");
    }

    static void install(ClassLoader cl) {
        Shade.hookAllPublic(cl, P + "qs.QSPanel", "reAttachMediaHost", new OnAttach());
        Shade.hookAllPublic(cl, P + "qs.QSPanel", "updateViewPositions", new NoShift());
        Shade.hookAllPublic(cl, P + "qs.QSFragment", "setQsExpansion", new OnOpenSlide());
        Shade.hookAllPublic(cl, P + "qs.QuickQSPanelController", "updateMediaExpansion", new OnQuickMedia());
        Shade.hookAllPublic(cl, P + "media.controls.ui.ColorSchemeTransition", "updateColorScheme", new NoColors());
        Shade.hookAllPublic(cl, PANEL, "bindPlayer", new OnBind());
        Shade.hookAllPublic(cl, P + "util.animation.TransitionLayout", "dispatchDraw", new OnPlayerDraw());
        try {
            de.robv.android.xposed.XposedBridge.hookMethod(ViewGroup.class.getDeclaredMethod("dispatchTouchEvent",
                    android.view.MotionEvent.class), new OnPlayerTouch());
        } catch (Throwable t) {
            Shade.log(t);
        }
    }

    /** Top margin over the player: settings.exe's padding and shadow, a gap, our title and inset. */
    static int topMargin() {
        return Look.px(Shade.PAD + WindowBox.SHADOW + BETWEEN + WindowBox.TITLE + INSET);
    }

    /** The panel's media host, if it has one. */
    static View host(ViewGroup panel) {
        try {
            return (View) Hook.field(panel.getClass(), "mMediaHostView").get(panel);
        } catch (Throwable t) {
            return null;
        }
    }

    /** music.exe around a panel's player: {left, top, right, bottom} in the container, or null. */
    static int[] windowAround(ViewGroup panel, View container) {
        if (panel == null || panel.getWidth() == 0) return null;
        View h = host(panel);
        if (DEBUG && System.currentTimeMillis() - lastLog > 2000) {
            lastLog = System.currentTimeMillis();
            StringBuilder sb = new StringBuilder(panel.getClass().getSimpleName() + " host=" + (h == null ? null : h.getParent() == panel));
            for (int i = 0; i < panel.getChildCount(); i++) {
                View c = panel.getChildAt(i);
                sb.append(" | ").append(c.getClass().getSimpleName()).append(c == h ? "*" : "").append(' ')
                        .append(c.getTop()).append("-").append(c.getBottom()).append(" ty").append(c.getTranslationY()).append(" v").append(c.getVisibility());
            }
            try {
                Object tl = Hook.field(panel.getClass(), "mTileLayout").get(panel);
                sb.append(" || tiles rows=").append(Hook.field(tl.getClass(), "mRows").get(tl))
                        .append(" cols=").append(Hook.field(tl.getClass(), "mColumns").get(tl))
                        .append(" recs=").append(((java.util.List<?>) Hook.field(tl.getClass(), "mRecords").get(tl)).size())
                        .append(" last=").append(Hook.field(tl.getClass(), "mLastTileBottom").get(tl));
            } catch (Throwable t) {
                sb.append(" tiles? ").append(t);
            }
            if (h != null) sb.append(" || host parent ").append(h.getParent() == null ? null : h.getParent().getClass().getSimpleName())
                    .append(" bg ").append(h instanceof ViewGroup && ((ViewGroup) h).getChildCount() > 0 ? String.valueOf(((ViewGroup) h).getChildAt(0).getBackground()) : "-");
            Shade.log(sb);
        }
        if (h == null || h.getParent() != panel || h.getVisibility() == View.GONE || h.getHeight() <= 0) return null;
        int y = Shade.offsetTop(panel, container), x = Shade.offsetLeft(panel, container);
        if (y == Integer.MIN_VALUE || x == Integer.MIN_VALUE) return null;
        return new int[]{x, y + h.getTop() - Look.px(WindowBox.TITLE + INSET), x + panel.getWidth(),
                y + h.getBottom() + Look.px(INSET + WindowBox.SHADOW)};
    }

    /** Where music.exe's top edge is at expansion e, or Integer.MAX_VALUE with no player. */
    static int top(ViewGroup quick, ViewGroup full, View qs, float e) {
        int[] a = windowAround(quick, qs), b = windowAround(full, qs);
        if (a == null && b == null) return Integer.MAX_VALUE;
        if (a == null) a = b;
        if (b == null) b = a;
        return Math.round(a[1] + (b[1] - a[1]) * e);
    }

    /** Drawn by Shade.OnQsDraw under QS's children, already clipped at the shade's edge. */
    /** Returns the window's bottom (shadow included), or -1 when there is none. */
    static int draw(Canvas c, ViewGroup quick, ViewGroup full, View qs, float e, int edge) {
        int[] a = windowAround(quick, qs), b = windowAround(full, qs);
        if (a == null && b == null) return -1;
        if (a == null) a = b;
        if (b == null) b = a;
        int top = Math.round(a[1] + (b[1] - a[1]) * e);
        int bottom = Math.min(qs.getHeight(), Math.round(a[3] + (b[3] - a[3]) * e));
        if (edge <= top + Look.px(WindowBox.TITLE)) return bottom;
        win.setBounds(Math.round(a[0] + (b[0] - a[0]) * e), top, Math.round(a[2] + (b[2] - a[2]) * e), bottom);
        win.draw(c);
        return bottom;
    }

    // --- hooks ---------------------------------------------------------------------------

    static final class OnAttach extends XC_MethodHook {
        @Override
        protected void afterHookedMethod(MethodHookParam p) {
            if (!Look.on) return;
            try {
                View h = (View) p.args[0];
                if (!(h.getLayoutParams() instanceof LinearLayout.LayoutParams)) return;
                LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) h.getLayoutParams();
                int m = topMargin();
                if (lp.topMargin != m) {
                    if (p.thisObject.getClass().getName().endsWith(".QuickQSPanel")) quickStockTop = lp.topMargin;
                    lp.topMargin = m;
                    h.setLayoutParams(lp);
                }
            } catch (Throwable t) {
                Shade.log(t);
            }
        }
    }

    /**
     * The quick panel moves what's under its tiles down by however much taller the tiles say they
     * are than they're laid out. With a player there, it sometimes says a whole row taller, and
     * "Open" lands on music.exe's title. Our quick tiles never grow, so nothing needs moving.
     */
    static final class NoShift extends XC_MethodHook {
        @Override
        protected void beforeHookedMethod(MethodHookParam p) {
            if (Look.on && p.thisObject.getClass().getName().endsWith(".QuickQSPanel")) p.setResult(null);
        }
    }

    /** The quick panel player's own top margin, before ours; -1 until seen. */
    static int quickStockTop = -1;
    static float stockNewPosition = Float.NaN;

    /**
     * QSFragment slides "Open" down once the shade is pulled past a fixed spot (mNewPosition, the
     * vendor's guess at where the quick player starts) plus the player's height. Our title bar
     * moves the player down, so move that spot down by the same amount.
     */
    static final class OnOpenSlide extends XC_MethodHook {
        @Override
        protected void beforeHookedMethod(MethodHookParam p) {
            if (!Look.on || quickStockTop < 0) return;
            try {
                java.lang.reflect.Field f = Hook.field(p.thisObject.getClass(), "mNewPosition");
                if (Float.isNaN(stockNewPosition)) stockNewPosition = f.getFloat(p.thisObject);
                f.setFloat(p.thisObject, stockNewPosition + topMargin() - quickStockTop);
            } catch (Throwable t) {
                Shade.log(t);
            }
        }
    }

    /** The quick panel's player collapsed, as SystemUI does in landscape: the inbox fits under it. */
    static final class OnQuickMedia extends XC_MethodHook {
        @Override
        protected void afterHookedMethod(MethodHookParam p) {
            if (!Look.on) return;
            try {
                Object host = Shade.get(p.thisObject, "mMediaHost");
                host.getClass().getMethod("setExpansion", float.class).invoke(host, 0f);
            } catch (Throwable t) {
                Shade.log(t);
            }
        }
    }

    /** No album colours: the player stays in the theme. */
    static final class NoColors extends XC_MethodHook {
        @Override
        protected void beforeHookedMethod(MethodHookParam p) {
            if (Look.on) p.setResult(false);
        }
    }

    /** bindPlayer, after: remember which song each player view shows, and draw it again. */
    static final class OnBind extends XC_MethodHook {
        @Override
        protected void afterHookedMethod(MethodHookParam p) {
            if (!Look.on) return;
            try {
                Object holder = Shade.get(p.thisObject, "mMediaViewHolder");
                if (holder == null || p.args.length == 0 || p.args[0] == null) return;
                View player = (View) Shade.get(holder, "player");
                if (player == null) return;
                Player.of(player).bind(p.args[0]);
                player.invalidate();
            } catch (Throwable t) {
                Shade.log(t);
            }
        }
    }

    /** TransitionLayout.dispatchDraw: our player instead of SystemUI's children. */
    static final class OnPlayerDraw extends XC_MethodHook {
        @Override
        protected void beforeHookedMethod(MethodHookParam p) {
            if (!Look.on) return;
            Player pl = Player.get((View) p.thisObject);
            if (pl == null) return;
            try {
                pl.draw((Canvas) p.args[0]);
                p.setResult(null);
            } catch (Throwable t) {
                Shade.log(t);
            }
        }
    }

    /**
     * ViewGroup.dispatchTouchEvent: our buttons on our players. (TransitionLayout doesn't declare it;
     * touches are rare, so the check on every ViewGroup costs next to nothing, unlike drawing.)
     */
    static final class OnPlayerTouch extends XC_MethodHook {
        @Override
        protected void beforeHookedMethod(MethodHookParam p) {
            if (!Look.on || Player.players.isEmpty()) return;
            Player pl = Player.get((View) p.thisObject);
            if (pl == null) return;
            try {
                p.setResult(pl.touch((android.view.MotionEvent) p.args[0]));
            } catch (Throwable t) {
                Shade.log(t);
            }
        }
    }

    /** The design's ProgressBar: an ink-bordered ground strip filled with bar1 up to the level. */
    static final class ProgressBox extends Drawable {
        private final Paint paint = new Paint();

        @Override
        public void draw(Canvas c) {
            Rect b = getBounds();
            int h = Look.px(12), line = Look.px(2);
            int top = b.centerY() - h / 2;
            Pix.box(c, paint, b.left, top, b.width(), h, Look.ground, Look.ink, 0, true, line, 0);
            int fill = Math.round((b.width() - 2 * line) * getLevel() / 10000f);
            if (fill > 0) Pix.rect(c, paint, Look.bar1, b.left + line, top + line, fill, h - 2 * line);
        }

        @Override
        protected boolean onLevelChange(int level) {
            invalidateSelf();
            return true;
        }

        @Override
        public int getIntrinsicHeight() {
            return Look.px(12);
        }

        @Override
        public void setAlpha(int a) {}

        @Override
        public void setColorFilter(ColorFilter cf) {}

        @Override
        public void setTintList(ColorStateList tint) {}

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
