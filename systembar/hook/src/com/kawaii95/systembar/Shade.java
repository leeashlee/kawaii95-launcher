package com.kawaii95.systembar;

import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.Paint;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * The pull-down shade, as the design canvas "Kawaii 95 notification shade" draws it. SystemUI
 * keeps every view and all its behaviour (taps, long-press, paging, the swipe); we only restyle:
 *
 * 1. the background: the theme ground with dots, instead of the grey scrim;
 * 2. the header: VT323 clock, DotGothic16 date and carrier, all in the ink;
 * 3. quick settings: a "settings.exe" window, page dots in its title bar, 4 tiles a row
 *    (1 row in the quick panel, 2 in the full one), each tile a bevelled box with a pixel icon
 *    and a DotGothic16 label (QsGlyphs). Tiles we have no icon for keep theirs, in the ink.
 *
 * Every hook catches its own errors (see Hook): a SystemUI that changed gets the stock look.
 */
final class Shade {
    static final String P = Hook.P;
    /**
     * The launcher's home tiles (K95Size in app/.../theme/K95Theme.kt, design/tokens.json), not the
     * canvas's smaller 4-a-row: 3 a row, 128 px tall, 10 px gaps, 24 px body labels (up to 2
     * lines). Icons are 42 px, not the launcher's 48: our 14-cell icons stay crisp at 3x.
     */
    static final int COLS = 3, TILE_H = 128, GAP = 10, PAD = 10, LABEL = 24, ICON = 42;

    /** Tile views we restyled, so the state hooks leave other LinearLayouts alone. */
    static final Set<Object> tiles = Collections.newSetFromMap(new WeakHashMap<Object, Boolean>());
    /** Each restyled tile's box: SystemUI swaps in its ripple pill now and then, and we put this back. */
    static final java.util.Map<View, TileBox> boxes = new WeakHashMap<>();
    static final Set<Object> panels = Collections.newSetFromMap(new WeakHashMap<Object, Boolean>());
    /** The top padding we last gave each panel, to tell it from SystemUI's own. */
    static final java.util.Map<View, Integer> paddedTop = new WeakHashMap<>();
    /** The ScrimController's state name (UNLOCKED, SHADE_LOCKED, KEYGUARD, BOUNCER...). */
    static volatile String scrimState = "";
    /** How far the shade is pulled down, 0..1 (ScrimController.mPanelExpansionFraction). */
    static volatile float expansion = 1f;

    static void install(ClassLoader cl) {
        String t = P + "qs.tileimpl.";
        hookCtors(cl, t + "QSTileViewImpl", new OnTile());
        hookCtors(cl, P + "qs.QuickQSOpenButton", new OnOpenButton());
        hookAll(cl, t + "QSTileViewImpl", "handleStateChanged", new OnTileState());
        hookAll(cl, t + "QSTileViewImpl", "setAllColors", new OnTileColors());
        hookAll(cl, t + "QSTileViewImpl", "updateFocusBackground", new OnTileFocus());
        hookAll(cl, t + "QSIconViewImpl", "getColor", new OnIconColor());
        hookAll(cl, t + "QSIconViewImpl", "updateIcon", new OnIcon());
        hookAll(cl, t + "QSIconViewImpl", "lambda$setIcon$0", new OnIcon());
        hookAll(cl, t + "QSTileViewImpl", "setClickable", new OnTileFocus());
        hookAll(cl, P + "qs.TileLayout", "setMaxColumns", new OnMaxColumns());
        hookAll(cl, P + "qs.PagedTileLayout", "setMaxColumns", new OnMaxColumns());
        hookAll(cl, P + "qs.SignalTileView", "setIcon", new OnSignalIcon());
        hookAll(cl, P + "qs.TileLayout", "updateResources", new OnGrid());
        // Both override updateResources and set their own row count after TileLayout's.
        hookAll(cl, P + "qs.SideLabelTileLayout", "updateResources", new OnGrid());
        hookAll(cl, P + "qs.QuickQSPanel$QQSSideLabelTileLayout", "updateResources", new OnGrid());
        hookAll(cl, P + "qs.TileLayout", "getCellHeight", new OnCellHeight());
        // Quick settings shows one row: hold only that many tiles, or the rest (hidden in it)
        // count as "already shown" and pop in at the end of the pull instead of fading in.
        hookAll(cl, P + "qs.QuickQSPanel", "getNumQuickTiles", new OnNumQuick());
        hookAll(cl, P + "qs.QSPanel", "onFinishInflate", new OnPanel());
        hookAll(cl, P + "qs.QSPanel", "updatePadding", new OnPanelPadding());
        hookAll(cl, P + "qs.QuickQSPanel", "updatePadding", new OnPanelPadding());
        hookAll(cl, P + "qs.QSContainerImpl", "dispatchDraw", new OnQsDraw());
        hookAll(cl, P + "qs.PagedTileLayout", "updateSelected", new OnPage());
        hookAll(cl, P + "statusbar.phone.ScrimController", "transitionTo", new OnScrimState());
        hookAll(cl, P + "scrim.ScrimView", "onDraw", new OnScrimDraw());
        hookAll(cl, P + "statusbar.phone.ScrimController", "calculateAndUpdatePanelExpansion", new OnExpansion());
        hookAll(cl, P + "shade.NotificationPanelViewController", "setExpandedHeightInternal", new OnShadeHeight());
        hookAll(cl, P + "statusbar.phone.ScrimController", "dispatchScrimsVisible", new OnScrimsVisible());
        hookAll(cl, P + "shade.ShadeHeaderController", "updateQsHeader", new OnHeader());
        hookAll(cl, P + "shade.ShadeHeaderController", "onViewAttached", new OnHeader());
        hookAll(cl, P + "shade.ShadeHeaderController", "onInit", new OnHeader());
        hookAll(cl, P + "shade.ShadeHeaderController", "updateHeaderLayoutByResources", new OnHeader());
        // The header clock's text stays see-through (the time is in the tray), whatever re-tints it.
        try {
            XposedBridge.hookMethod(TextView.class.getMethod("setTextColor", int.class), new KeepClockHidden());
            XposedBridge.hookMethod(TextView.class.getMethod("setTextColor", android.content.res.ColorStateList.class),
                    new KeepClockHidden());
            XposedBridge.hookMethod(TextView.class.getDeclaredMethod("onDraw", Canvas.class), new KeepClockHidden());
            XposedBridge.hookMethod(ViewGroup.class.getDeclaredMethod("dispatchTouchEvent", android.view.MotionEvent.class),
                    new OnTitleTouch());
        } catch (Throwable err) {
            log(err);
        }
        // The header stays in its slim (quick) layout in both views: it is the taskbar.
        hookAll(cl, P + "shade.ShadeHeaderController", "updatePosition", new OnHeaderPosition());
        // The header clock's tap is the taskbar's Start button: it opens the launcher.
        hookAll(cl, P + "shade.ShadeHeaderController", "launchClockActivity$app_release", new OnStart());
        for (String m : new String[] {"updateShowPercent", "updatePercentView", "updatePercentText",
                "scaleBatteryMeterViews", "onConfigurationChanged", "onBatteryUnknownStateChanged"})
            hookAll(cl, P + "battery.BatteryMeterView", m, new Hook.OnBatteryMeasure());
        hookAll(cl, t + "QSIconViewImpl", "onConfigurationChanged", new OnIconSize());
        hookAll(cl, P + "qs.footer.ui.binder.FooterActionsViewBinder", "bindButton", new OnFooterButton());
        hookAll(cl, P + "qs.QSFooterView", "onFinishInflate", new OnFooterEdit());
        hookAll(cl, P + "settings.brightness.BrightnessSliderView", "onFinishInflate", new OnSlider());
        // Header texts: SystemUI re-applies its own font and colour; ours wins.
        try {
            XposedBridge.hookMethod(TextView.class.getDeclaredMethod("setTypeface", android.graphics.Typeface.class, int.class), new KeepFace());
            XposedBridge.hookMethod(TextView.class.getDeclaredMethod("setTypeface", android.graphics.Typeface.class), new KeepFace());
            XposedBridge.hookMethod(TextView.class.getDeclaredMethod("setTextColor", int.class), new KeepColor());
            XposedBridge.hookMethod(TextView.class.getDeclaredMethod("setTextColor", android.content.res.ColorStateList.class), new KeepColor());
        } catch (Throwable e) {
            log(e);
        }
    }

    // --- helpers -------------------------------------------------------------------------

    static void hookCtorsPublic(ClassLoader cl, String cls, XC_MethodHook h) {
        hookCtors(cl, cls, h);
    }

    static void hookAllPublic(ClassLoader cl, String cls, String name, XC_MethodHook h) {
        hookAll(cl, cls, name, h);
    }

    private static void hookAll(ClassLoader cl, String cls, String name, XC_MethodHook h) {
        try {
            int n = 0;
            for (Method m : Class.forName(cls, false, cl).getDeclaredMethods()) {
                if (m.getName().equals(name)) {
                    XposedBridge.hookMethod(m, h);
                    n++;
                }
            }
            if (n == 0) log("no " + cls + "." + name);
        } catch (Throwable e) {
            log("can't hook " + cls + "." + name + ": " + e);
        }
    }

    private static void hookCtors(ClassLoader cl, String cls, XC_MethodHook h) {
        try {
            for (java.lang.reflect.Constructor<?> c : Class.forName(cls, false, cl).getDeclaredConstructors()) {
                XposedBridge.hookMethod(c, h);
            }
        } catch (Throwable e) {
            XposedBridge.log("k95bar: can't hook " + cls + "(): " + e);
        }
    }

    static void log(Object o) {
        android.util.Log.w("k95bar", String.valueOf(o), o instanceof Throwable ? (Throwable) o : null);
    }

    static Object get(Object o, String field) throws Exception {
        return Hook.field(o.getClass(), field).get(o);
    }

    static void text(TextView v, android.graphics.Typeface face, int sizePx) {
        if (v == null) return;
        v.setTypeface(face);
        v.setTextColor(Look.ink);
        v.setIncludeFontPadding(false);
        if (sizePx > 0 && v.getTextSize() != sizePx) v.setTextSize(TypedValue.COMPLEX_UNIT_PX, sizePx);
    }

    // --- tiles ---------------------------------------------------------------------------

    /** After the tile view is built: stack icon over label, our box behind them. */
    static final class OnTile extends XC_MethodHook {
        @Override
        protected void afterHookedMethod(MethodHookParam p) {
            try {
                LinearLayout tile = (LinearLayout) p.thisObject;
                Look.init(tile.getContext());
                if (!Look.on) return;
                tiles.add(tile);
                tile.setOrientation(LinearLayout.VERTICAL);
                tile.setGravity(Gravity.CENTER);
                int pad = Look.px(4);
                tile.setPaddingRelative(pad, pad, pad, pad);
                TileBox box = new TileBox();
                boxes.put(tile, box);
                tile.setBackground(box);
                tile.setClipChildren(true);
                int icon = Look.px(ICON);
                for (int i = 0; i < tile.getChildCount(); i++) {
                    View c = tile.getChildAt(i);
                    String cls = c.getClass().getName();
                    if (i == 0) {
                        c.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, icon));
                        iconSize(c);
                    } else if (cls.endsWith("IgnorableChildLinearLayout")) {
                        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                        lp.topMargin = Look.px(4);
                        c.setLayoutParams(lp);
                        styleLabels(tile);
                    } else {
                        c.setVisibility(View.GONE); // chevron / side icon
                    }
                }
            } catch (Throwable e) {
                log(e);
            }
        }
    }

    static void styleLabels(View tile) throws Exception {
        TextView label = (TextView) get(tile, "label");
        text(label, Look.body, Look.px(LABEL));
        label.setGravity(Gravity.CENTER);
        label.setLineSpacing(0, 1f);
        if (label.getMaxLines() != 2) {
            label.setSingleLine(false);
            label.setMaxLines(2);
        }
        label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        label.setSelected(false);
        TextView second = (TextView) get(tile, "secondaryLabel");
        if (second != null) second.setVisibility(View.GONE);
    }

    static final class OnTileState extends XC_MethodHook {
        @Override
        protected void afterHookedMethod(MethodHookParam p) {
            if (!Look.on || !tiles.contains(p.thisObject)) return;
            try {
                View tile = (View) p.thisObject;
                Object state = p.args[0];
                int s = state.getClass().getField("state").getInt(state);
                TileBox box = boxes.get(tile);
                if (box != null) {
                    box.state = s;
                    if (tile.getBackground() != box) tile.setBackground(box);
                    box.invalidateSelf();
                }
                styleLabels(tile);
                Object spec = state.getClass().getField("spec").get(state);
                String name = spec == null ? null : QsGlyphs.LABELS.get(spec.toString());
                if (name != null) {
                    TextView label = (TextView) get(tile, "label");
                    if (!name.contentEquals(label.getText())) label.setText(name);
                }
            } catch (Throwable e) {
                log(e);
            }
        }
    }

    /** Labels and chevrons stay ink; the background colour goes to the stock drawable we replaced. */
    static final class OnTileColors extends XC_MethodHook {
        @Override
        protected void beforeHookedMethod(MethodHookParam p) {
            if (!Look.on || !tiles.contains(p.thisObject)) return;
            for (int i = 1; i < p.args.length; i++) p.args[i] = Look.ink;
        }
    }

    static final class OnTileFocus extends XC_MethodHook {
        @Override
        protected void afterHookedMethod(MethodHookParam p) {
            if (!Look.on || !tiles.contains(p.thisObject)) return;
            View tile = (View) p.thisObject;
            TileBox box = boxes.get(tile);
            if (box == null) return;
            // updateFocusBackground(isFocus, state) and setClickable(clickable) both set a stock background.
            if (p.method.getName().equals("updateFocusBackground")) box.focused = Boolean.TRUE.equals(p.args[0]);
            if (tile.getBackground() != box) tile.setBackground(box);
            box.invalidateSelf();
        }
    }

    /** Every tile icon in the ink, on or off. */
    static final class OnIconColor extends XC_MethodHook {
        @Override
        protected void afterHookedMethod(MethodHookParam p) {
            if (Look.on) p.setResult(Look.ink);
        }
    }

    static String[] glyphFor(Object state) {
        try {
            Object spec = state.getClass().getField("spec").get(state);
            String name = spec == null ? null : QsGlyphs.BY_SPEC.get(spec.toString());
            return name == null ? null : QsGlyphs.BY_NAME.get(name);
        } catch (Throwable e) {
            return null;
        }
    }

    /** After SystemUI sets a tile's icon: ours instead, if we have one for that tile. */
    static final class OnIcon extends XC_MethodHook {
        @Override
        protected void afterHookedMethod(MethodHookParam p) {
            if (!Look.on) return;
            try {
                String[] g = glyphFor(p.args[1]);
                if (g == null) return;
                ImageView v = (ImageView) p.args[0];
                if (v.getDrawable() instanceof GlyphDrawable && g == ((GlyphDrawable) v.getDrawable()).grid()) return;
                // Its own size is the full icon size: some tile icon views don't scale it up.
                GlyphDrawable d = new GlyphDrawable(g, 14, Look.px(ICON) / 14);
                try {
                    Method set = v.getClass().getMethod("setState", Class.forName(
                            P + "plugins.qs.QSTile$SlashState", false, v.getClass().getClassLoader()), android.graphics.drawable.Drawable.class);
                    set.invoke(v, null, d);
                } catch (NoSuchMethodException | ClassNotFoundException e) {
                    v.setImageDrawable(d);
                }
                v.setPadding(0, 0, 0, 0);
                v.setImageTintList(android.content.res.ColorStateList.valueOf(Look.ink));
            } catch (Throwable e) {
                log(e);
            }
        }
    }

    /** Wi-Fi and mobile tiles draw in/out arrows and overlays over the icon: ours has none. */
    static final class OnSignalIcon extends XC_MethodHook {
        @Override
        protected void afterHookedMethod(MethodHookParam p) {
            if (!Look.on || p.args.length != 2 || glyphFor(p.args[0]) == null) return;
            // The icon sits in a frame at the stock 28 px: fill the frame, which we sized.
            try {
                View sig = (View) get(p.thisObject, "mSignal");
                ViewGroup.LayoutParams lp = sig.getLayoutParams();
                if (lp != null && lp.width != ViewGroup.LayoutParams.MATCH_PARENT) {
                    lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                    lp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                    sig.setLayoutParams(lp);
                }
            } catch (Throwable e) {
                log(e);
            }
            for (String f : new String[]{"mIn", "mOut", "mOverlay"}) {
                try {
                    View v = (View) get(p.thisObject, f);
                    if (v != null) v.setVisibility(View.GONE);
                } catch (Throwable ignored) {}
            }
        }
    }

    // --- grid ----------------------------------------------------------------------------

    static boolean quick(Object layout) {
        return layout.getClass().getName().contains("QQS");
    }

    /** 4 tiles a row; the quick panel shows 1 row, the full one 2 a page. */
    static final class OnGrid extends XC_MethodHook {
        @Override
        protected void afterHookedMethod(MethodHookParam p) {
            if (!Look.on) return;
            try {
                Object l = p.thisObject;
                Class<?> c = l.getClass();
                Look.init(((View) l).getContext());
                Hook.field(c, "mResourceColumns").setInt(l, COLS);
                Hook.field(c, "mMaxAllowedRows").setInt(l, quick(l) ? 1 : 2);
                Hook.field(c, "mResourceCellHeight").setInt(l, Look.px(TILE_H));
                Hook.field(c, "mCellMarginHorizontal").setInt(l, Look.px(GAP));
                Hook.field(c, "mCellMarginVertical").setInt(l, Look.px(GAP));
                Hook.field(c, "mSidePadding").setInt(l, 0);
                Method cols = Class.forName(P + "qs.TileLayout", false, c.getClassLoader()).getDeclaredMethod("updateColumns");
                cols.setAccessible(true);
                if ((Boolean) cols.invoke(l)) p.setResult(true);
                ((View) l).requestLayout();
            } catch (Throwable e) {
                log(e);
            }
        }
    }

    /** The phone's QS caps the columns itself: we want COLS. */
    static final class OnNumQuick extends XC_MethodHook {
        @Override
        protected void beforeHookedMethod(MethodHookParam p) {
            if (Look.on) p.setResult(COLS);
        }
    }

    static final class OnMaxColumns extends XC_MethodHook {
        @Override
        protected void beforeHookedMethod(MethodHookParam p) {
            if (Look.on) p.args[0] = COLS;
        }
    }

    /** Tiles are 62 px tall, whatever the label font would ask for. */
    static final class OnCellHeight extends XC_MethodHook {
        @Override
        protected void beforeHookedMethod(MethodHookParam p) {
            if (Look.on) p.setResult(Look.px(TILE_H));
        }
    }

    // --- settings.exe window -------------------------------------------------------------

    static final class OnPanel extends XC_MethodHook {
        @Override
        protected void afterHookedMethod(MethodHookParam p) {
            try {
                View panel = (View) p.thisObject;
                Look.init(panel.getContext());
                if (!Look.on) return;
                panels.add(panel);
                // No background of its own: QSContainerImpl draws one window for both stages (OnQsDraw).
                pad(panel);
            } catch (Throwable e) {
                log(e);
            }
        }
    }

    /** How much lower the full panel starts than the quick one (stock), in design px. */
    static final int BIG_HEADER_ROOM = 104;

    /** Room for the title bar above the first row, the bevel at the sides, the shadow. */
    static void pad(View panel) {
        int extraTop = Look.px(WindowBox.TITLE + PAD), side = Look.px(PAD);
        // The full panel leaves room for the big header; the taskbar header is slim in both
        // views, so settings.exe sits at the same height as in the quick view.
        // There, clock.exe sits above it: it starts that much (and a gap) lower.
        if (!panel.getClass().getName().endsWith("QuickQSPanel"))
            extraTop += ClockWindow.height() + Look.px(Music.BETWEEN - WindowBox.SHADOW) - Look.px(BIG_HEADER_ROOM);
        Integer done = paddedTop.get(panel);
        int top = panel.getPaddingTop();
        if (done == null || done != top) {
            top += extraTop;
            paddedTop.put(panel, top);
        }
        panel.setPaddingRelative(side, top, side + Look.px(WindowBox.SHADOW),
                Math.max(panel.getPaddingBottom(), Look.px(PAD + WindowBox.SHADOW)));
    }

    static final class OnPanelPadding extends XC_MethodHook {
        @Override
        protected void afterHookedMethod(MethodHookParam p) {
            if (!Look.on || !panels.contains(p.thisObject)) return;
            try {
                pad((View) p.thisObject);
            } catch (Throwable e) {
                log(e);
            }
        }
    }

    /** The one settings.exe window, shared by the quick and the full stage. */
    static final WindowBox window = new WindowBox("\u2665 settings.exe", 1);

    /** Top of v in container's coordinates (layout positions, scroll included), or MIN_VALUE. */
    static int offsetTop(View v, View container) {
        int y = 0;
        for (View c = v; c != container; ) {
            y += c.getTop() - c.getScrollY();
            if (!(c.getParent() instanceof View)) return Integer.MIN_VALUE;
            c = (View) c.getParent();
        }
        return y + v.getScrollY();
    }

    static int offsetLeft(View v, View container) {
        int x = 0;
        for (View c = v; c != container; ) {
            x += c.getLeft() - c.getScrollX();
            if (!(c.getParent() instanceof View)) return Integer.MIN_VALUE;
            c = (View) c.getParent();
        }
        return x + v.getScrollX();
    }

    /** The window around a panel's content: {left, top, right, bottom} in the container, or null. */
    static int[] windowAround(ViewGroup panel, View container) {
        if (panel == null || panel.getWidth() == 0) return null;
        int first = -1, last = -1;
        View media = Music.host(panel); // in its own window, music.exe
        for (int i = 0; i < panel.getChildCount(); i++) {
            View c = panel.getChildAt(i);
            if (c == media) continue;
            // Not GONE, rather than VISIBLE: the footer is INVISIBLE until the shade opens.
            if (c.getVisibility() != View.GONE && c.getHeight() > 0) {
                if (first < 0) first = c.getTop();
                last = c.getBottom();
            }
        }
        if (first < 0) return null;
        int y = offsetTop(panel, container), x = offsetLeft(panel, container);
        if (y == Integer.MIN_VALUE || x == Integer.MIN_VALUE) return null;
        return new int[]{x, y + first - Look.px(WindowBox.TITLE + PAD), x + panel.getWidth(),
                y + last + Look.px(PAD + WindowBox.SHADOW)};
    }

    /**
     * Under QS's children: one window from the quick panel's size (shade half open) to the full
     * panel's (fully open), following QS's own expansion, so it grows with the pull while the
     * tiles cross-fade inside it, as the stock background does.
     */
    static int quickId;
    static java.lang.ref.WeakReference<ViewGroup> quickView;
    /** The QS container, to redraw our window as the shade moves. */
    static java.lang.ref.WeakReference<View> qsView;
    static final int[] loc = new int[2];
    static Method reveal;

    static final class OnQsDraw extends XC_MethodHook {
        @Override
        protected void beforeHookedMethod(MethodHookParam p) {
            if (!Look.on) return;
            try {
                ViewGroup qs = (ViewGroup) p.thisObject;
                window.clearHits();
                Music.win.clearHits();
                ClockWindow.win.clearHits();
                window.owner = qs;
                Music.win.owner = qs;
                if (window.onSize == null) window.onSize = () ->
                        WindowBox.statusBar(window.size == WindowBox.MAXIMIZE ? "expandSettingsPanel" : "expandNotificationsPanel");
                if (qsView == null || qsView.get() != qs) qsView = new java.lang.ref.WeakReference<View>(qs);
                // Shade shut, or closing past it: nothing (SystemUI hides its own pieces by fading
                // and clipping them, which our drawing doesn't get).
                float e = Hook.field(qs.getClass(), "mQsExpansion").getFloat(qs);
                if ((e > 0f) != (qsExp > 0f) && scrims != null) {
                    // Settings pulled over the lock screen, or put away: redraw the ground.
                    qsExp = e;
                    View behind = (View) get(scrims, "mScrimBehind");
                    if (behind != null) behind.invalidate();
                }
                qsExp = e;
                // Lock screen: SystemUI keeps an empty QS container there; draw only once pulled.
                if (shadeHeight <= 0 || !qs.isShown() || !shadeOpen()) return;
                View header = (View) get(qs, "mHeader");
                ViewGroup scroll = (ViewGroup) get(qs, "mQSPanelContainer");
                if (quickId == 0 && header != null) quickId = Hook.id(header, "quick_qs_panel");
                ViewGroup quick = quickView == null ? null : quickView.get();
                if (quick == null && header != null) {
                    quick = (ViewGroup) header.findViewById(quickId);
                    quickView = new java.lang.ref.WeakReference<>(quick);
                }
                ViewGroup full = scroll == null || scroll.getChildCount() == 0 ? null : (ViewGroup) scroll.getChildAt(0);
                int[] a = windowAround(quick, qs), b = windowAround(full, qs);
                if (a == null && b == null) return;
                if (a == null) a = b;
                if (b == null) b = a;
                e = Math.max(0f, Math.min(1f, e));
                int top = Math.round(a[1] + (b[1] - a[1]) * e), bottom = Math.round(a[3] + (b[3] - a[3]) * e);
                // Never below what QS has revealed so far (its stock background's edge).
                if (reveal == null) {
                    reveal = Class.forName(P + "qs.QSContainerImpl", false, qs.getClass().getClassLoader())
                            .getDeclaredMethod("calculateContainerHeight");
                    reveal.setAccessible(true);
                }
                int shown = (Integer) reveal.invoke(qs);
                bottom = Math.max(Math.min(a[3], b[3]), Math.min(Math.max(bottom, shown), Math.max(a[3], b[3])));
                bottom = Math.min(bottom, qs.getHeight());
                // The revealed height counts the player too: stop above music.exe.
                int music = Music.top(quick, full, qs, e);
                if (music != Integer.MAX_VALUE) bottom = Math.min(bottom, music - Look.px(Music.BETWEEN));
                window.top = 0;
                window.bottom = -1;
                window.showPages = e > 0.5f;
                window.size = e > 0.5f ? WindowBox.MINIMIZE : WindowBox.MAXIMIZE;
                window.setBounds(Math.round(a[0] + (b[0] - a[0]) * e), top, Math.round(a[2] + (b[2] - a[2]) * e), bottom);
                // Cut off at the shade's edge as it's pulled or closed.
                Canvas c = (Canvas) p.args[0];
                qs.getLocationOnScreen(loc);
                int edge = Math.round(shadeHeight) - loc[1];
                if (edge <= top + Look.px(WindowBox.TITLE)) return;
                int save = c.save();
                c.clipRect(0, 0, qs.getWidth(), edge);
                // Under notifications scrolled up over QS, as QS's own children are.
                android.graphics.Path fancy = (android.graphics.Path) get(qs, "mFancyClippingPath");
                if (fancy != null && !fancy.isEmpty()) {
                    c.translate(0f, -qs.getTranslationY());
                    c.clipOutPath(fancy);
                    c.translate(0f, qs.getTranslationY());
                }
                // clock.exe above settings.exe in the opened view: drawn first, where the quick
                // view's settings.exe is, so settings.exe slides down off it as settings open.
                if (e > 0f) ClockWindow.draw(c, qs, window.getBounds().left, a[1], window.getBounds().right);
                window.draw(c);
                Music.draw(c, quick, full, qs, e, edge);
                c.restoreToCount(save);
            } catch (Throwable e) {
                log(e);
            }
        }
    }

    /** Page dots in the title bar follow the tile pager. */
    private static Method pageNumber;

    static final class OnPage extends XC_MethodHook {
        @Override
        protected void afterHookedMethod(MethodHookParam p) {
            if (!Look.on) return;
            try {
                View pager = (View) p.thisObject;
                java.util.List<?> pages = (java.util.List<?>) get(pager, "mPages");
                int n = 0;
                for (Object pg : pages) if (!((java.util.List<?>) get(pg, "mRecords")).isEmpty()) n++;
                if (pageNumber == null) {
                    pageNumber = Hook.field(pager.getClass(), "mPages").getDeclaringClass().getDeclaredMethod("getCurrentPageNumber");
                    pageNumber.setAccessible(true);
                }
                int cur = (Integer) pageNumber.invoke(pager);
                if (window.pages != n || window.page != cur) {
                    window.pages = n;
                    window.page = cur;
                    pager.getRootView().invalidate();
                }
            } catch (Throwable e) {
                log(e);
            }
        }
    }

    // --- background ----------------------------------------------------------------------

    static final class OnScrimState extends XC_MethodHook {
        @Override
        protected void afterHookedMethod(MethodHookParam p) {
            try {
                scrims = p.thisObject;
                Object s = get(p.thisObject, "mState");
                String now = s == null ? "" : s.toString();
                scrimState = now;
            } catch (Throwable e) {
                log(e);
            }
        }
    }

    static Object scrims;
    /** The shade's pulled-down height in px (what reveals its content); -1 until known. */
    static volatile float shadeHeight = -1;

    static final class OnShadeHeight extends XC_MethodHook {
        @Override
        protected void afterHookedMethod(MethodHookParam p) {
            if (!Look.on) return;
            try {
                float h = Hook.field(p.thisObject.getClass(), "mExpandedHeight").getFloat(p.thisObject);
                if (h == shadeHeight) return;
                shadeHeight = h;
                boolean partial = groundPartial();
                if (partial != wasPartial && scrims != null) {
                    wasPartial = partial;
                    // Tell SystemUI again whether the screen is covered (see OnScrimsVisible).
                    Method m = scrims.getClass().getDeclaredMethod("dispatchScrimsVisible");
                    m.setAccessible(true);
                    m.invoke(scrims);
                }
                View qs = qsView == null ? null : qsView.get();
                if (qs != null) qs.invalidate();
                if (scrims != null && shadeState()) {
                    View behind = (View) get(scrims, "mScrimBehind");
                    if (behind != null) behind.invalidate();
                }
            } catch (Throwable e) {
                log(e);
            }
        }
    }

    /** The ground slides down with the shade: redraw it as the shade moves. */
    static final class OnExpansion extends XC_MethodHook {
        @Override
        protected void afterHookedMethod(MethodHookParam p) {
            if (!Look.on) return;
            try {
                float f = Hook.field(p.thisObject.getClass(), "mPanelExpansionFraction").getFloat(p.thisObject);
                if (f == expansion) return;
                expansion = f;
                View behind = (View) get(p.thisObject, "mScrimBehind");
                if (behind != null && shadeState()) behind.invalidate();
            } catch (Throwable e) {
                log(e);
            }
        }
    }

    static boolean wasPartial;

    /** True while our ground covers only part of the screen (the shade is still moving). */
    static boolean groundPartial() {
        if (!Look.on || scrims == null || !shadeState() || shadeHeight < 0) return false;
        try {
            View behind = (View) get(scrims, "mScrimBehind");
            return behind != null && expansion < 1f && shadeHeight < behind.getHeight();
        } catch (Throwable e) {
            return false;
        }
    }

    /**
     * Stock SystemUI calls the screen covered ("opaque") once its black scrim is fully faded in,
     * and Android then stops drawing the home screen behind it. Our ground only reaches the
     * shade's edge while it moves, so until it covers the screen we call it see-through.
     */
    static final class OnScrimsVisible extends XC_MethodHook {
        @Override
        protected void afterHookedMethod(MethodHookParam p) {
            try {
                if (!groundPartial()) return;
                Object sc = p.thisObject;
                java.lang.reflect.Field vis = Hook.field(sc.getClass(), "mScrimsVisibility");
                if (vis.getInt(sc) != 2) return;
                vis.setInt(sc, 1);
                @SuppressWarnings("unchecked")
                java.util.function.Consumer<Integer> l = (java.util.function.Consumer<Integer>) get(sc, "mScrimVisibleListener");
                if (l != null) l.accept(1);
            } catch (Throwable e) {
                log(e);
            }
        }
    }

    /** QSContainerImpl.mQsExpansion: 0 = quick settings, 1 = full settings open. */
    static volatile float qsExp;

    /** The shade is out: pulled over an app or home, or settings pulled over the lock screen. */
    static boolean shadeOpen() {
        return shadeState() || ("KEYGUARD".equals(scrimState) && qsExp > 0f);
    }

    static boolean shadeState() {
        return "UNLOCKED".equals(scrimState) || "SHADE_LOCKED".equals(scrimState);
    }

    private static final Paint dotsPaint = new Paint();

    /**
     * With the shade down on an unlocked phone: the behind scrim draws our dotted ground, opaque,
     * sliding down with the shade (its bottom edge follows the pull),
     * instead of SystemUI's fade, which is full by 30% of the pull and so showed before the rest.
     * The notification scrim draws nothing. Lock screen, bouncer and the rest keep the stock scrims.
     */
    static final class OnScrimDraw extends XC_MethodHook {
        @Override
        protected void beforeHookedMethod(MethodHookParam p) {
            if (!Look.on || !shadeOpen()) return;
            try {
                View v = (View) p.thisObject;
                int id = v.getId();
                if (id == Hook.id(v, "scrim_behind")) {
                    android.graphics.drawable.Drawable d = (android.graphics.drawable.Drawable) get(v, "mDrawable");
                    int a = d == null ? 255 : d.getAlpha();
                    float f = Math.max(0f, Math.min(1f, expansion));
                    int h = v.getHeight();
                    // Follow the shade's own edge; the scrim fraction runs ahead of it.
                    int bottom = f >= 1f || shadeHeight < 0 ? Math.round(h * f) : Math.min(h, Math.round(shadeHeight));
                    // Over the lock screen the stock scrim may be clear: draw the ground anyway.
                    if ((a > 0 || !shadeState()) && bottom > 0) {
                        Canvas c = (Canvas) p.args[0];
                        int save = c.save();
                        c.translate(0, bottom - h);
                        DotsDrawing.draw(c, dotsPaint, v.getWidth(), h, 255);
                        c.restoreToCount(save);
                    }
                    p.setResult(null);
                } else if (id == Hook.id(v, "scrim_notifications")) {
                    p.setResult(null);
                }
            } catch (Throwable e) {
                log(e);
            }
        }
    }

    // --- header --------------------------------------------------------------------------

    static final class OnHeader extends XC_MethodHook {
        @Override
        protected void afterHookedMethod(MethodHookParam p) {
            try {
                Object h = p.thisObject;
                TextView clock = (TextView) get(h, "clock");
                Look.init(clock.getContext());
                if (!Look.on) return;
                header(clock, Look.numbers);
                // The time moves into the tray; the clock's place (and touch area) is the Start button.
                hiddenClocks.add(clock);
                clock.setTextColor(0);
                header((TextView) get(h, "date"), Look.body);
                header((TextView) get(h, "no_carrier_text"), Look.body);
                header((TextView) get(h, "shade_carrier_text"), Look.body);
                Object icons = get(h, "iconManager");
                if (icons != null) icons.getClass().getMethod("setTint", int.class).invoke(icons, Look.ink);
                // The phone maker squeezes the carrier name before the small header's clock into
                // 45dp and scrolls it ("SIM c"). The full header shows it in full, so here it goes.
                View head = (View) get(h, "header");
                View carrier = head.findViewById(Hook.id(head, "qqs_carrier_group_parent"));
                if (carrier != null && carrier.getTag(CARRIER_TAG) == null) {
                    carrier.setTag(CARRIER_TAG, "k95");
                    carrier.getClass().getMethod("setMaxWidth", int.class).invoke(carrier, 0);
                    if (carrier instanceof ViewGroup)
                        for (int i = 0; i < ((ViewGroup) carrier).getChildCount(); i++)
                            ((ViewGroup) carrier).getChildAt(i).setAlpha(0f);
                    carrier.requestLayout();
                }
                Object battery = get(h, "batteryIcon");
                if (battery instanceof ViewGroup)
                    Hook.headerTray((ViewGroup) get(h, "iconContainer"), (ViewGroup) battery);
                TrayView tray = Hook.trays.get(get(h, "iconContainer"));
                if (tray != null) tray.showClock();
                if (!(head.getBackground() instanceof Taskbar)) {
                    final Taskbar bar = taskbars.containsKey(head) ? taskbars.get(head) : new Taskbar(clock);
                    taskbars.put(head, bar);
                    head.setBackground(bar);
                    final View band = head;
                    Rect r = bar.start(new Rect(0, 0, Look.px(480), Look.px(48)));
                    clock.setMinWidth(r.right);
                    clock.setOnTouchListener((v, e) -> {
                        band.postInvalidateOnAnimation();
                        return false;
                    });
                }
            } catch (Throwable e) {
                log(e);
            }
        }
    }

    private static final int CARRIER_TAG = 0x6b950001;

    static final Set<TextView> hiddenClocks = Collections.newSetFromMap(new WeakHashMap<>());
    static final java.util.Map<View, Taskbar> taskbars = new WeakHashMap<>();

    /** Taps on the windows' title bar buttons, through the view each window is drawn on. */
    static final class OnTitleTouch extends XC_MethodHook {
        @Override
        protected void beforeHookedMethod(MethodHookParam p) {
            if (!Look.on) return;
            try {
                Boolean r = Notifs.listTouch(p.thisObject, (android.view.MotionEvent) p.args[0]);
                if (r != null) {
                    p.setResult(r);
                    return;
                }
            } catch (Throwable t) {
                log(t);
            }
            for (WindowBox w : WindowBox.all) {
                if (w.owner != p.thisObject) continue;
                try {
                    Boolean r = w.touch((android.view.MotionEvent) p.args[0]);
                    if (r != null) {
                        p.setResult(r);
                        return;
                    }
                } catch (Throwable t) {
                    log(t);
                }
            }
        }
    }

    static final class KeepClockHidden extends XC_MethodHook {
        @Override
        protected void beforeHookedMethod(MethodHookParam p) {
            if (hiddenClocks.isEmpty() || !Look.on || !hiddenClocks.contains(p.thisObject)) return;
            if (p.args[0] instanceof Canvas) p.setResult(null); // onDraw: the Start button is drawn there
            else p.args[0] = p.args[0] instanceof Integer ? (Object) 0 : android.content.res.ColorStateList.valueOf(0);
        }
    }

    static final class OnHeaderPosition extends XC_MethodHook {
        @Override
        protected void beforeHookedMethod(MethodHookParam p) {
            if (!Look.on) return;
            try {
                Object header = get(p.thisObject, "header");
                header.getClass().getMethod("setProgress", float.class).invoke(header, 0f);
                p.setResult(null);
            } catch (Throwable e) {
                log(e);
            }
        }
    }

    static final class OnStart extends XC_MethodHook {
        @Override
        protected void beforeHookedMethod(MethodHookParam p) {
            if (!Look.on) return;
            try {
                android.content.Intent home = new android.content.Intent(android.content.Intent.ACTION_MAIN)
                        .addCategory(android.content.Intent.CATEGORY_HOME)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
                Object starter = get(p.thisObject, "activityStarter");
                starter.getClass().getMethod("postStartActivityDismissingKeyguard", android.content.Intent.class, int.class)
                        .invoke(starter, home, 0);
                p.setResult(null);
            } catch (Throwable e) {
                log(e);
            }
        }
    }

    /** The "Open ⌄" button under the quick tiles: a bevelled pixel button like Manage. */
    static final class OnOpenButton extends XC_MethodHook {
        @Override
        protected void afterHookedMethod(MethodHookParam p) {
            try {
                TextView b = (TextView) p.thisObject;
                Look.init(b.getContext());
                if (!Look.on || b.getBackground() instanceof ButtonBox) return;
                b.setBackground(new ButtonBox());
                header(b, Look.title);
                b.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Look.px(24));
                b.setAllCaps(false);
                int padX = Look.px(20);
                // Pixelify's line box sits high without font padding: push the text to the middle.
                b.setGravity(android.view.Gravity.CENTER);
                b.setPadding(padX, Look.px(6), padX, 0);
                for (android.graphics.drawable.Drawable d : b.getCompoundDrawablesRelative())
                    if (d != null) d.mutate().setColorFilter(Look.ink, android.graphics.PorterDuff.Mode.SRC_IN);
                for (android.graphics.drawable.Drawable d : b.getCompoundDrawables())
                    if (d != null) d.mutate().setColorFilter(Look.ink, android.graphics.PorterDuff.Mode.SRC_IN);
            } catch (Throwable e) {
                log(e);
            }
        }
    }

    /** Header texts and the font each keeps. */
    static final java.util.Map<TextView, android.graphics.Typeface> faces = new WeakHashMap<>();

    static void header(TextView v, android.graphics.Typeface face) {
        if (v == null) return;
        faces.put(v, face);
        v.setTypeface(face);
        v.setTextColor(Look.ink);
        v.setIncludeFontPadding(false);
    }

    static final class KeepFace extends XC_MethodHook {
        @Override
        protected void beforeHookedMethod(MethodHookParam p) {
            if (faces.isEmpty() || !Look.on) return;
            android.graphics.Typeface f = faces.get(p.thisObject);
            if (f != null) p.args[0] = f;
        }
    }

    static final class KeepColor extends XC_MethodHook {
        @Override
        protected void beforeHookedMethod(MethodHookParam p) {
            if (faces.isEmpty() || !Look.on || !faces.containsKey(p.thisObject)) return;
            p.args[0] = p.args[0] instanceof Integer ? (Object) Look.ink : android.content.res.ColorStateList.valueOf(Look.ink);
        }
    }

    // --- tile icon size ------------------------------------------------------------------

    static void iconSize(View iconView) {
        try {
            Hook.field(iconView.getClass(), "mIconSizePx").setInt(iconView, Look.px(ICON));
            // Wi-Fi and mobile tiles wrap the icon in a frame; the icon itself must fill it.
            try {
                View sig = (View) get(iconView, "mSignal");
                if (sig != null) sig.setLayoutParams(new android.widget.FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            } catch (NoSuchFieldException ignored) {
            }
            iconView.requestLayout();
        } catch (Throwable e) {
            log(e);
        }
    }

    static final class OnIconSize extends XC_MethodHook {
        @Override
        protected void afterHookedMethod(MethodHookParam p) {
            View v = (View) p.thisObject;
            if (Look.on && v.getParent() != null && tiles.contains(v.getParent())) iconSize(v);
        }
    }

    // --- footer --------------------------------------------------------------------------

    /** A footer button: our box behind, our icon at 3x, if we have one for it. */
    static void footer(View button, ImageView icon, String glyph) {
        ButtonBox box = button.getBackground() instanceof ButtonBox ? (ButtonBox) button.getBackground() : new ButtonBox();
        if (button.getBackground() != box) button.setBackground(box);
        String[] g = glyph == null ? null : QsGlyphs.BY_NAME.get(glyph);
        if (icon == null) return;
        int size = Look.px(42);
        ViewGroup.LayoutParams lp = icon.getLayoutParams();
        if (lp != null && (lp.width != size || lp.height != size) && icon != button) {
            lp.width = size;
            lp.height = size;
            icon.setLayoutParams(lp);
        }
        if (g != null) {
            icon.setImageDrawable(new GlyphDrawable(g, 14));
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            icon.setPadding(0, 0, 0, 0);
        }
        icon.setColorFilter(Look.ink, android.graphics.PorterDuff.Mode.SRC_IN);
    }

    static final class OnFooterButton extends XC_MethodHook {
        @Override
        protected void afterHookedMethod(MethodHookParam p) {
            if (!Look.on || p.args[1] == null) return;
            try {
                Object holder = p.args[0];
                View view = (View) holder.getClass().getMethod("getView").invoke(holder);
                ImageView icon = (ImageView) holder.getClass().getMethod("getIcon").invoke(holder);
                int id = view.getId();
                String g = id == Hook.id(view, "settings_button_container") ? "gear"
                        : id == Hook.id(view, "pm_lite") ? "power" : null;
                footer(view, icon, g);
            } catch (Throwable e) {
                log(e);
            }
        }
    }

    static final class OnFooterEdit extends XC_MethodHook {
        @Override
        protected void afterHookedMethod(MethodHookParam p) {
            try {
                View footer = (View) p.thisObject;
                Look.init(footer.getContext());
                if (!Look.on) return;
                // SystemUI's page dots: ours are in the title bar. Their whole row goes, with its height.
                View dots = footer.findViewById(Hook.id(footer, "footer_page_indicator"));
                if (dots != null && dots.getParent() instanceof View) ((View) dots.getParent()).setVisibility(View.GONE);
                View edit = footer.findViewById(android.R.id.edit);
                if (!(edit instanceof ImageView)) return;
                ViewGroup.LayoutParams lp = edit.getLayoutParams();
                lp.height = Look.px(64);
                edit.setLayoutParams(lp);
                footer(edit, (ImageView) edit, "edit");
                int pad = (Look.px(64) - Look.px(42)) / 2; // icon at 42 px, like settings and power
                edit.setPadding(0, pad, 0, pad);
            } catch (Throwable e) {
                log(e);
            }
        }
    }

    // --- brightness ----------------------------------------------------------------------

    static final class OnSlider extends XC_MethodHook {
        @Override
        protected void afterHookedMethod(MethodHookParam p) {
            try {
                View v = (View) p.thisObject;
                Look.init(v.getContext());
                if (!Look.on) return;
                android.widget.SeekBar bar = (android.widget.SeekBar) get(v, "mSlider");
                SliderDrawable d = new SliderDrawable();
                bar.setBackground(null);
                bar.setThumb(null);
                bar.setProgressDrawable(d);
                bar.setPaddingRelative(Look.px(SliderDrawable.LEFT), 0, Look.px(SliderDrawable.RIGHT), 0);
                Look.track(bar);
            } catch (Throwable e) {
                log(e);
            }
        }
    }

    private Shade() {}
}
