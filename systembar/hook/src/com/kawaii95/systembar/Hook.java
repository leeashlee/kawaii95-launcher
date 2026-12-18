package com.kawaii95.systembar;

import android.content.Context;
import android.graphics.Rect;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.WeakHashMap;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * LSPosed entry point. Runs only inside SystemUI (com.android.systemui).
 *
 * What it changes:
 * 1. the status bar background: a raised Win95 strip in the theme colours;
 * 2. the clock: VT323;
 * 3. every status icon's tint: the theme ink, whatever app is in front (the bar is always light);
 * 4. the battery view and the alarm/DND/vibrate/mute/headset/airplane/Wi-Fi/mobile icons: hidden, and our pixel tray
 *    ({@link TrayView}) drawn in their place, on the status bar and on the lock screen.
 *
 * Each hook is wrapped: if SystemUI changes, we log "k95bar:" and leave that part stock. A crash
 * in SystemUI would restart it over and over, so nothing here may throw.
 */
public final class Hook implements IXposedHookLoadPackage {
    static final String TARGET = "com.android.systemui";
    static final String P = TARGET + ".";
    /** Slots the tray draws itself (framework status_bar_* slot names). */
    static final Set<String> HIDE = new HashSet<>(Arrays.asList("alarm_clock", "zen", "volume", "mute", "headset", "airplane", "wifi", "mobile"));

    /** StatusIconContainers next to one of our trays: only these lose the slots above. */
    static final Set<Object> containers = Collections.newSetFromMap(new WeakHashMap<Object, Boolean>());
    static final Set<Object> batteries = Collections.newSetFromMap(new WeakHashMap<Object, Boolean>());
    static final Set<Object> clocks = Collections.newSetFromMap(new WeakHashMap<Object, Boolean>());
    static Object darkDispatcher;
    /** Each tray, by the StatusIconContainer beside it. */
    static final java.util.Map<Object, TrayView> trays = new WeakHashMap<>();
    static boolean retintHooked;

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lp) {
        if (!TARGET.equals(lp.packageName)) return;
        // This SystemUI isn't on lp.classLoader yet: wait for its Application and use its loader.
        try {
            XposedBridge.hookMethod(android.app.Instrumentation.class.getDeclaredMethod(
                    "callApplicationOnCreate", android.app.Application.class), new OnApp());
        } catch (Throwable t) {
            XposedBridge.log("k95bar: " + t);
        }
    }

    static boolean installed;

    static final class OnApp extends XC_MethodHook {
        @Override
        protected void beforeHookedMethod(MethodHookParam p) {
            try {
                android.app.Application app = (android.app.Application) p.args[0];
                if (installed || !TARGET.equals(app.getPackageName())) return;
                installed = true;
                if (Look.crashGuard(app)) install(app.getClassLoader());
            } catch (Throwable t) {
                XposedBridge.log(t);
            }
        }
    }

    static void install(ClassLoader cl) {
        hook(cl, P + "statusbar.phone.PhoneStatusBarView", "onFinishInflate", new OnBar(true));
        hook(cl, P + "statusbar.phone.KeyguardStatusBarView", "onFinishInflate", new OnBar(false));
        hook(cl, P + "statusbar.phone.DarkIconDispatcherImpl", "applyDarkIntensity", new OnDark(), float.class);
        hook(cl, P + "statusbar.phone.DarkIconDispatcherImpl", "setIconsDarkArea", new OnDarkArea(), ArrayList.class);
        hook(View.class.getClassLoader(), "android.view.View", "setVisibility", new OnVisibility(), int.class);
        hook(cl, P + "statusbar.policy.Clock", "onDarkChanged", new OnClock(), ArrayList.class, float.class, int.class);
        for (String c : new String[]{"statusbar.StatusBarIconView", "statusbar.StatusBarWifiView",
                "statusbar.StatusBarMobileView", "statusbar.pipeline.shared.ui.view.ModernStatusBarView"}) {
            hook(cl, P + c, "isIconVisible", new OnIconVisible());
        }
    }

    private static void hook(ClassLoader cl, String cls, String name, XC_MethodHook h, Class<?>... args) {
        try {
            Method m = Class.forName(cls, false, cl).getDeclaredMethod(name, args);
            XposedBridge.hookMethod(m, h);
        } catch (Throwable t) {
            XposedBridge.log("k95bar: can't hook " + cls + "." + name + ": " + t);
        }
    }

    static int id(View v, String name) {
        return v.getResources().getIdentifier(name, "id", TARGET);
    }

    static Field field(Class<?> c, String name) throws NoSuchFieldException {
        for (Class<?> k = c; k != null; k = k.getSuperclass()) {
            try {
                Field f = k.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {}
        }
        throw new NoSuchFieldException(name);
    }

    static void styleClock(TextView clock) {
        clock.setTypeface(Look.numbers);
        clock.setIncludeFontPadding(false);
        float size = Look.px(28);
        if (clock.getTextSize() != size) clock.setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
    }

    /** Put a tray at the end of a system_icons row, hide the battery view beside it. */
    static void installTray(View root) {
        int sysId = id(root, "system_icons");
        View sys = sysId == 0 ? null : root.findViewById(sysId);
        if (!(sys instanceof LinearLayout)) {
            XposedBridge.log("k95bar: no system_icons in " + root.getClass().getName());
            return;
        }
        LinearLayout row = (LinearLayout) sys;
        if (row.getTag(sysId) != null) return;
        row.setTag(sysId, "k95");
        row.setBackground(new TrayBox());
        row.setPaddingRelative(Look.px(8), row.getPaddingTop(), row.getPaddingEnd(), row.getPaddingBottom());
        Look.track(row);
        View battery = row.findViewById(id(root, "battery"));
        // Hidden, and kept hidden (OnVisibility): BatteryMeterViewController shows it again when
        // the icon settings change. It must stay in the tree: Dagger looks it up by id later.
        if (battery != null) {
            batteries.add(battery);
            battery.setVisibility(View.GONE);
        }
        View icons = row.findViewById(id(root, "statusIcons"));
        if (icons instanceof ViewGroup) {
            containers.add(icons);
            // Same spacing as TrayView's items: gap between icons, gap before the tray, no extra end padding.
            try {
                field(icons.getClass(), "mIconSpacing").setInt(icons, Look.px(9));
            } catch (Throwable t) {
                XposedBridge.log("k95bar: icon spacing " + t);
            }
            icons.setPaddingRelative(icons.getPaddingStart(), icons.getPaddingTop(), 0, icons.getPaddingBottom());
        }
        TrayView tray = new TrayView(row.getContext());
        if (icons != null) trays.put(icons, tray);
        row.addView(tray, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
    }

    // Named classes, not anonymous ones: d8 crashes on anonymous subclasses of a classpath-only class.
    static final class OnBar extends XC_MethodHook {
        private final boolean phoneBar;

        OnBar(boolean phoneBar) {
            this.phoneBar = phoneBar;
        }

        @Override
        protected void afterHookedMethod(MethodHookParam p) {
            try {
                View bar = (View) p.thisObject;
                Look.init(bar.getContext());
                if (!Look.on) return;
                if (!retintHooked) {
                    retintHooked = true;
                    Look.onChange(new Retint());
                    new Retint().run(); // icons tinted before we were ready
                }
                if (phoneBar) {
                    bar.setBackground(new BarBackground());
                    Look.track(bar);
                    View clock = bar.findViewById(id(bar, "clock"));
                    if (clock instanceof TextView) {
                        clocks.add(clock);
                        styleClock((TextView) clock);
                    }
                }
                installTray(bar);
            } catch (Throwable t) {
                XposedBridge.log(t);
            }
        }
    }

    /** Status icons always take the theme ink: our bar is light whatever app is in front. */
    static final class OnDark extends XC_MethodHook {
        @Override
        protected void beforeHookedMethod(MethodHookParam p) {
            Object d = p.thisObject;
            if (darkDispatcher == null) darkDispatcher = d;
            if (!Look.on) return;
            try {
                field(d.getClass(), "mDarkIntensity").setFloat(d, 1f);
                field(d.getClass(), "mIconTint").setInt(d, Look.ink);
                Method apply = d.getClass().getDeclaredMethod("applyIconTint");
                apply.setAccessible(true);
                apply.invoke(d);
                p.setResult(null);
            } catch (Throwable t) {
                XposedBridge.log(t);
            }
        }
    }

    static final class Retint implements Runnable {
        @Override
        public void run() {
            if (darkDispatcher == null) return;
            try {
                Method m = darkDispatcher.getClass().getDeclaredMethod("applyDarkIntensity", float.class);
                m.invoke(darkDispatcher, 1f);
            } catch (Throwable t) {
                XposedBridge.log(t);
            }
        }
    }

    /** No "light area" exceptions: icons outside it would turn white on our light bar. */
    static final class OnDarkArea extends XC_MethodHook {
        @Override
        protected void beforeHookedMethod(MethodHookParam p) {
            if (Look.on) p.args[0] = new ArrayList<Rect>();
        }
    }

    /** SystemUI re-applies the clock's text style now and then; put VT323 back. */
    static final class OnClock extends XC_MethodHook {
        @Override
        protected void afterHookedMethod(MethodHookParam p) {
            if (!Look.on || !clocks.contains(p.thisObject)) return;
            try {
                styleClock((TextView) p.thisObject);
            } catch (Throwable t) {
                XposedBridge.log(t);
            }
        }
    }



    static final class OnVisibility extends XC_MethodHook {
        @Override
        protected void beforeHookedMethod(MethodHookParam p) {
            if (Look.on && batteries.contains(p.thisObject)) p.args[0] = View.GONE;
        }
    }

    /**
     * Slots the tray draws are hidden from SystemUI's row. For the Glyphs ones SystemUI still
     * decides when they show: we pass its answer to the tray, which draws our pixel version.
     */
    static final class OnIconVisible extends XC_MethodHook {
        @Override
        protected void afterHookedMethod(MethodHookParam p) {
            if (!Look.on) return;
            try {
                View v = (View) p.thisObject;
                Object box = v.getParent();
                if (!containers.contains(box)) return;
                String slot = (String) v.getClass().getMethod("getSlot").invoke(v);
                if (Glyphs.BY_SLOT.containsKey(slot)) {
                    TrayView t = trays.get(box);
                    if (t != null) t.slot(slot, Boolean.TRUE.equals(p.getResult()));
                    p.setResult(false);
                } else if (HIDE.contains(slot)) {
                    p.setResult(false);
                }
            } catch (Throwable t) {
                XposedBridge.log(t);
            }
        }
    }
}
