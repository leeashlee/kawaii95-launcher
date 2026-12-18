package com.kawaii95.systembar;

import java.lang.reflect.Member;
import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * Debug only (ON = false ships): counts each hooked method's calls and the time they take
 * (the original method plus every hook on it) and logs the top ones every 5 s under "k95prof".
 */
final class Prof {
    static final boolean ON = false;

    private static final Map<String, long[]> stats = new ConcurrentHashMap<>();
    private static boolean started;
    private static final ThreadLocal<java.util.ArrayDeque<Long>> starts =
            ThreadLocal.withInitial(java.util.ArrayDeque::new);

    static void watch(Member m) {
        if (!ON) return;
        final String name = m.getDeclaringClass().getSimpleName() + "." + m.getName();
        XposedBridge.hookMethod(m, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam p) {
                starts.get().push(System.nanoTime());
            }

            @Override
            protected void afterHookedMethod(MethodHookParam p) {
                java.util.ArrayDeque<Long> q = starts.get();
                if (q.isEmpty()) return;
                long t = q.pop();
                long[] s = stats.get(name);
                if (s == null) {
                    s = new long[2];
                    stats.put(name, s);
                }
                s[0]++;
                s[1] += System.nanoTime() - t;
            }
        });
        start();
    }

    /** Counts who asks for a new layout: the view's class and the first caller outside android.view/widget. */
    static void traceLayouts() {
        if (!ON) return;
        try {
            XposedBridge.hookMethod(android.view.View.class.getDeclaredMethod("requestLayout"), new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam p) {
                    if (android.os.Looper.myLooper() != android.os.Looper.getMainLooper()) return;
                    android.view.View v = (android.view.View) p.thisObject;
                    // Only the first request per layout pass (later ones just walk up the tree).
                    if (v.isLayoutRequested()) return;
                    String who = "?";
                    StackTraceElement[] st = new Throwable().getStackTrace();
                    for (StackTraceElement e : st) {
                        String c = e.getClassName();
                        if (c.startsWith("android.view.") || c.startsWith("android.widget.") || c.startsWith("de.robv")
                                || c.startsWith("LSPHooker") || c.startsWith("java.") || c.startsWith("com.kawaii95.systembar.Prof")
                                || c.startsWith("org.lsposed") || c.startsWith("J.") || c.contains("Xposed") || c.startsWith("android.animation")) continue;
                        // LSPosed's own frames are renamed to short names like "i3.a".
                        if (!c.startsWith("com.") && !c.startsWith("androidx.")) continue;
                        if (who.equals("?")) who = c.substring(c.lastIndexOf('.') + 1) + "." + e.getMethodName();
                        else {
                            who = who + " < " + c.substring(c.lastIndexOf('.') + 1) + "." + e.getMethodName();
                            break;
                        }
                    }
                    String key = "LAYOUT " + v.getClass().getSimpleName() + " <- " + who;
                    long[] s = stats.get(key);
                    if (s == null) {
                        s = new long[2];
                        stats.put(key, s);
                    }
                    s[0]++;
                    s[1] += 1000000; // sort by count
                }
            });
        } catch (Throwable e) {
            XposedBridge.log(e);
        }
        start();
    }

    private static synchronized void start() {
        if (started) return;
        started = true;
        Thread t = new Thread(() -> {
            while (true) {
                try {
                    Thread.sleep(5000);
                } catch (InterruptedException e) {
                    return;
                }
                if (stats.isEmpty()) continue;
                ArrayList<Map.Entry<String, long[]>> list = new ArrayList<>(stats.entrySet());
                list.sort((a, b) -> Long.compare(b.getValue()[1], a.getValue()[1]));
                StringBuilder sb = new StringBuilder("5s:");
                for (int i = 0; i < Math.min(14, list.size()); i++) {
                    long[] v = list.get(i).getValue();
                    sb.append(String.format(" | %s x%d %.1fms", list.get(i).getKey(), v[0], v[1] / 1e6));
                }
                stats.clear();
                android.util.Log.w("k95prof", sb.toString());
            }
        }, "k95prof");
        t.setDaemon(true);
        t.start();
    }
}
