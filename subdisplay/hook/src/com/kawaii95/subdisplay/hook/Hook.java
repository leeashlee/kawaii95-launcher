package com.kawaii95.subdisplay.hook;

import android.app.Activity;
import android.graphics.drawable.Drawable;
import android.media.session.MediaSession;
import android.os.Bundle;
import android.widget.ImageView;

import java.lang.reflect.Method;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * LSPosed entry point. Runs only inside the outer-screen app (com.hnlens.app.subdisplay).
 *
 * The OEM app reads the song title, artist and player icon from the active media session, but
 * not its position or length. We hook the method it gets the session token in, open our own
 * MediaController on the same token, and fill the overlay's time row, progress bar and album art
 * (see {@link Music}). The OEM code keeps doing everything else.
 *
 * Every hook is wrapped: if the OEM app changes, we log and do nothing rather than crash it.
 */
public final class Hook implements IXposedHookLoadPackage {
    static final String TARGET = "com.hnlens.app.subdisplay";

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lp) throws Throwable {
        if (!TARGET.equals(lp.packageName)) return;
        Class<?> main = Class.forName(TARGET + ".MainActivity", false, lp.classLoader);

        // 1. after the layout is inflated: find our views, set the pixel font on song names
        Method onCreate = find(main, "onCreate", Bundle.class);
        XposedBridge.hookMethod(onCreate, new OnCreate(main));

        // 2. the method that receives the playing session's token (obfuscated name: match by type)
        int n = 0;
        for (Method m : main.getDeclaredMethods()) {
            Class<?>[] ps = m.getParameterTypes();
            if (ps.length != 1 || ps[0] != MediaSession.Token.class) continue;
            XposedBridge.hookMethod(m, new OnToken());
            n++;
        }
        if (n == 0) XposedBridge.log("k95: no MediaSession.Token method in MainActivity");

        // 3. the OEM puts the player's app icon on music_icon; swap in the album art when we have it
        XposedBridge.hookMethod(ImageView.class.getDeclaredMethod("setImageDrawable", Drawable.class),
                new OnSetImage());
    }

    // Named classes, not anonymous ones: d8 (build-tools 34) crashes on anonymous subclasses of
    // a classpath-only class.
    static final class OnCreate extends XC_MethodHook {
        private final Class<?> main;

        OnCreate(Class<?> main) {
            this.main = main;
        }

        @Override
        protected void afterHookedMethod(MethodHookParam p) {
            if (!main.isInstance(p.thisObject)) return;
            try {
                Music.get().attach((Activity) p.thisObject);
            } catch (Throwable t) {
                XposedBridge.log(t);
            }
        }
    }

    static final class OnToken extends XC_MethodHook {
        @Override
        protected void afterHookedMethod(MethodHookParam p) {
            try {
                Music.get().onToken((MediaSession.Token) p.args[0]);
            } catch (Throwable t) {
                XposedBridge.log(t);
            }
        }
    }

    static final class OnSetImage extends XC_MethodHook {
        @Override
        protected void beforeHookedMethod(MethodHookParam p) {
            try {
                Music.get().filterIcon(p);
            } catch (Throwable t) {
                XposedBridge.log(t);
            }
        }
    }

    /** A declared method on c or the nearest superclass that declares it. */
    static Method find(Class<?> c, String name, Class<?>... args) throws NoSuchMethodException {
        for (Class<?> k = c; k != null; k = k.getSuperclass()) {
            try {
                return k.getDeclaredMethod(name, args);
            } catch (NoSuchMethodException ignored) {
            }
        }
        throw new NoSuchMethodException(name);
    }
}
