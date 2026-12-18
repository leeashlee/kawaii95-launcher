package com.kawaii95.systembar;

import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

import de.robv.android.xposed.XC_MethodHook;

/**
 * The shade's notifications as the design's inbox: one "inbox" window around the list, each
 * notification a card (ground, bevel border), its texts in the pixel fonts, and the footer's
 * Manage / Clear all as bevel buttons. SystemUI keeps the rows, their layout and behaviour.
 */
final class Notifs {
    private static final String P = "com.android.systemui.";
    private static final String R = P + "statusbar.notification.";

    /** The card's spacing (design: 8 px between cards, 8 px inside the window). */
    static final int GAP = 8, INSET = 8;
    /** The scrollbar's gutter at the right of the inbox list, and the scrollbar itself (design px). */
    static final int SB_ROOM = 24, SB = 22;

    static final WindowBox inbox = new WindowBox("inbox", 2);

    static void install(ClassLoader cl) {
        // An expanded group paints its header in the stock card colour: keep it see-through.
        Shade.hookAllPublic(cl, P + "statusbar.notification.stack.NotificationChildrenContainer",
                "updateHeaderForExpansion", new OnGroupHeader());
        // Square corners: notification rows, groups and the shelf round to this radius.
        Shade.hookCtorsPublic(cl, P + "statusbar.notification.RoundableState", new OnRadius());
        Shade.hookAllPublic(cl, P + "statusbar.notification.RoundableState", "setMaxRadius", new OnRadius());
        Shade.hookAllPublic(cl, P + "statusbar.notification.row.ExpandableNotificationRow", "onFocusChanged", new OnRowFocus());
        Shade.hookAllPublic(cl, P + "statusbar.StatusBarIconView", "onDraw", new OnNotifIcon());
        for (String m : new String[]{"onFinishInflate", "setTextColor", "setText", "onConfigurationChanged"})
            Shade.hookAllPublic(cl, P + "statusbar.EmptyShadeView", m, new OnEmpty());
        inbox.icon = QsGlyphs.BY_NAME.get("mail");
        hookAll(cl, R + "row.NotificationBackgroundView", "draw", new OnCardDraw());
        hookAll(cl, R + "row.ExpandableNotificationRow", "onNotificationUpdated", new OnRowUpdated());
        hookAll(cl, R + "row.NotificationContentView", "setContractedChild", new OnChild());
        hookAll(cl, R + "row.NotificationContentView", "setExpandedChild", new OnChild());
        hookAll(cl, R + "row.NotificationContentView", "setHeadsUpChild", new OnChild());
        hookAll(cl, R + "stack.NotificationChildrenContainer", "recreateNotificationHeader", new OnGroupHeader());
        hookAll(cl, R + "stack.NotificationStackScrollLayout", "initView", new OnStackPadding());
        hookAll(cl, R + "stack.NotificationStackScrollLayout", "updateSidePadding", new OnStackPadding());
        hookAll(cl, R + "row.ExpandableView", "getScreenWidth", new OnScreenWidth());
        hookAll(cl, R + "stack.StackScrollAlgorithm", "updateResources", new OnStackGaps());
        hookAll(cl, R + "stack.NotificationStackScrollLayout", "dispatchDraw", new OnStackDraw());
        hookAll(cl, R + "stack.NotificationStackScrollLayout", "onLayout", new OnStackLayout());
        hookAll(cl, R + "row.FooterView", "updateColors", new OnFooter());
        // A group's one-line children (title + text on one line).
        hookAll(cl, R + "row.HybridNotificationView", "bind", new OnGroupHeader());
        hookAll(cl, R + "row.HybridGroupManager", "bindFromNotification", new OnHybrid());
    }

    private static void hookAll(ClassLoader cl, String cls, String name, XC_MethodHook h) {
        Shade.hookAllPublic(cl, cls, name, h);
    }

    // --- cards ---------------------------------------------------------------------------

    private static final Paint cardPaint = new Paint();

    /**
     * NotificationBackgroundView.draw(Canvas, Drawable): in place of the rounded background,
     * our card in the same bounds (onDraw has already clipped it to the visible part).
     */
    static final class OnCardDraw extends XC_MethodHook {
        @Override
        protected void beforeHookedMethod(MethodHookParam p) {
            if (!Look.on || p.args.length != 2 || p.args[1] == null) return;
            try {
                View v = (View) p.thisObject;
                Canvas c = (Canvas) p.args[0];
                int h = Hook.field(v.getClass(), "mActualHeight").getInt(v);
                int w = Hook.field(v.getClass(), "mActualWidth").getInt(v);
                if (w <= 0) w = v.getWidth();
                if (h <= 0) return;
                View row = (View) v.getParent();
                boolean pressed = row != null && row.isPressed();
                cardPaint.setAntiAlias(false);
                // Design NotifCard: ground, 2 px bevel-colour border. Pressed: sunk, in the dots colour.
                Pix.box(c, cardPaint, 0, 0, w, h, pressed ? Look.dots : Look.ground, Look.bevel, Look.bevel,
                        !pressed, Look.px(2), 0);
                p.setResult(null);
            } catch (Throwable e) {
                Shade.log(e);
            }
        }
    }

    // --- texts ---------------------------------------------------------------------------

    private static final int TITLE = 1, TEXT = 2, SMALL = 3, TIME = 4, ICON = 5, PILL = 6, PILL_ICON = 7;
    private static Map<Integer, Integer> roles;

    /** The template's view ids (android's and SystemUI's own) and what each is in the card. */
    private static Map<Integer, Integer> roles(View v) {
        if (roles != null) return roles;
        Map<Integer, Integer> m = new HashMap<>();
        Resources sys = Resources.getSystem();
        // SystemUI's resources: a notification's views may carry the posting app's.
        Resources ui = Look.app() != null ? Look.app().getResources() : v.getResources();
        String[][] table = {
                {"title", "1"}, {"text", "2"}, {"big_text", "2"}, {"app_name_text", "3"}, {"header_text", "3"},
                {"header_text_secondary", "3"}, {"header_text_divider", "3"}, {"header_text_secondary_divider", "3"},
                {"time_divider", "3"}, {"time", "4"}, {"chronometer", "4"}, {"icon", "5"},
                {"inbox_text0", "2"}, {"inbox_text1", "2"}, {"inbox_text2", "2"}, {"inbox_text3", "2"},
                {"inbox_text4", "2"}, {"inbox_text5", "2"}, {"inbox_text6", "2"},
                {"conversation_text", "1"}, {"message_name", "1"}, {"message_text", "2"},
                {"expand_button_number", "4"}, {"expand_button_pill", "6"}, {"expand_button_icon", "7"},
        };
        for (String[] t : table) {
            int id = sys.getIdentifier(t[0], "id", "android");
            if (id != 0) m.put(id, Integer.parseInt(t[1]));
        }
        String[][] own = {{"notification_title", "1"}, {"notification_text", "2"}, {"expand_button_number", "4"}};
        for (String[] t : own) {
            int id = ui.getIdentifier(t[0], "id", "com.android.systemui");
            if (id != 0) m.put(id, Integer.parseInt(t[1]));
        }
        roles = m;
        return m;
    }

    /** Restyles a notification's views (a row, a content child or a group header). */
    static void style(View root) {
        if (!Look.on || root == null) return;
        try {
            walk(root, roles(root), 0);
        } catch (Throwable e) {
            Shade.log(e);
        }
    }

    private static void walk(View v, Map<Integer, Integer> roles, int depth) {
        if (depth > 24) return;
        Integer role = roles.get(v.getId());
        if (role != null) {
            if (v instanceof TextView) text((TextView) v, role);
            else if (role == ICON && v instanceof ImageView) icon((ImageView) v);
            else if (role == PILL) {
                if (!(v.getBackground() instanceof PillBox)) v.setBackground(new PillBox());
            } else if (role == PILL_ICON && v instanceof ImageView) {
                ((ImageView) v).setColorFilter(Look.ink);
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            // Not into another row: a group's children are styled by their own updates.
            for (int i = 0; i < g.getChildCount(); i++) {
                View c = g.getChildAt(i);
                if (c.getClass().getSimpleName().equals("ExpandableNotificationRow")) continue;
                walk(c, roles, depth + 1);
            }
        }
    }

    private static void text(TextView t, int role) {
        Typeface face;
        int size;
        switch (role) {
            case TITLE: face = Look.numbers; size = 32; break; // design 22 VT323, scaled like the tiles
            case TIME: face = Look.numbers; size = 26; break;
            case SMALL: face = Look.body; size = 18; break;
            default: face = Look.body; size = 20; break;
        }
        Shade.header(t, face);
        int px = Look.px(size);
        if (t.getTextSize() != px) t.setTextSize(TypedValue.COMPLEX_UNIT_PX, px);
        t.setAlpha(role == SMALL ? 0.8f : 1f);
    }

    /** The app's small icon: ink, in a square tinted box with an ink border (design NotifCard). */
    private static void icon(ImageView v) {
        IconBox box = v.getBackground() instanceof IconBox ? (IconBox) v.getBackground() : new IconBox();
        if (v.getBackground() != box) v.setBackground(box);
        v.setColorFilter(Look.ink);
        v.setImageTintList(android.content.res.ColorStateList.valueOf(Look.ink));
        // Apps in AppGlyphs show their Lucid icon, drawn by the box; the app's own icon is hidden.
        String[] g = AppGlyphs.BY_PACKAGE.get(packageOf(v));
        if (box.glyph != g) {
            box.glyph = g;
            box.invalidateSelf();
        }
        v.setImageAlpha(g == null ? 255 : 0);
    }

    /** The package that posted the notification a view belongs to, or null. */
    static String packageOf(View v) {
        for (android.view.ViewParent q = v.getParent(); q instanceof View; q = q.getParent()) {
            if (!q.getClass().getName().endsWith("ExpandableNotificationRow")) continue;
            try {
                Object entry = q.getClass().getMethod("getEntry").invoke(q);
                Object sbn = entry.getClass().getMethod("getSbn").invoke(entry);
                return ((android.service.notification.StatusBarNotification) sbn).getPackageName();
            } catch (Throwable t) {
                return null;
            }
        }
        return null;
    }

    /** A 2 px ink square filled with bar1. */
    static final class IconBox extends android.graphics.drawable.Drawable {
        private final Paint paint = new Paint();
        String[] glyph;

        @Override
        public void draw(Canvas c) {
            android.graphics.Rect b = getBounds();
            Pix.box(c, paint, b.left, b.top, b.width(), b.height(), Look.bar1, Look.ink, 0, true, Look.px(2), 0);
            if (glyph == null) return;
            int gw = glyph[0].length(), gh = glyph.length;
            int cell = Math.max(1, Math.min(Look.px(2), (Math.min(b.width(), b.height()) - Look.px(12)) / Math.max(gw, gh)));
            int x = b.left + (b.width() - gw * cell) / 2, y = b.top + (b.height() - gh * cell) / 2;
            paint.setColor(Look.ink);
            paint.setFilterBitmap(false);
            c.drawBitmap(GlyphDrawable.mask(glyph), null, new android.graphics.Rect(x, y, x + gw * cell, y + gh * cell), paint);
        }

        @Override
        public void setAlpha(int a) {}

        @Override
        public void setColorFilter(android.graphics.ColorFilter cf) {}

        @Override
        public void setTint(int tint) {}

        @Override
        public void setTintList(android.content.res.ColorStateList tint) {}

        @Override
        public int getOpacity() {
            return android.graphics.PixelFormat.TRANSLUCENT;
        }
    }

    /** The expand pill ("2 v"): ground with an ink border, square. Ignores SystemUI's tints. */
    static final class PillBox extends android.graphics.drawable.Drawable {
        private final Paint paint = new Paint();

        @Override
        public void draw(Canvas c) {
            android.graphics.Rect b = getBounds();
            Pix.box(c, paint, b.left, b.top, b.width(), b.height(), Look.ground, Look.ink, 0, true, Look.px(2), 0);
        }

        @Override
        public void setAlpha(int a) {}

        @Override
        public void setColorFilter(android.graphics.ColorFilter cf) {}

        @Override
        public void setTint(int tint) {}

        @Override
        public void setTintList(android.content.res.ColorStateList tint) {}

        @Override
        public int getOpacity() {
            return android.graphics.PixelFormat.TRANSLUCENT;
        }
    }

    /** "No notifications" and "Unlock to see older notifications": Pixelify, in the theme ink. */
    static final class OnEmpty extends XC_MethodHook {
        @Override
        protected void afterHookedMethod(MethodHookParam p) {
            if (!Look.on) return;
            try {
                for (String f : new String[]{"mEmptyText", "mEmptyFooterText"}) {
                    TextView t = (TextView) Shade.get(p.thisObject, f);
                    if (t == null) continue;
                    Shade.header(t, Look.title);
                    float size = Look.px(f.equals("mEmptyText") ? 26 : 20);
                    if (t.getTextSize() != size) t.setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
                    t.setAllCaps(false);
                    t.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(Look.ink));
                }
            } catch (Throwable t) {
                Shade.log(t);
            }
        }
    }

    /**
     * Icons in the overflow shelf: the app's notification icon cut to a 14 x 14 grid, each cell on
     * or off, drawn in 2 px blocks of theme ink (as the album cover is pixelated); the dot it
     * shrinks to is a square.
     */
    static final class OnNotifIcon extends XC_MethodHook {
        private static final int GRID = 14;
        private static final java.util.Map<android.graphics.drawable.Drawable, android.graphics.Bitmap> masks =
                new java.util.WeakHashMap<>();
        private static final Paint paint = new Paint();

        static {
            paint.setFilterBitmap(false);
            paint.setAntiAlias(false);
        }

        @Override
        protected void beforeHookedMethod(MethodHookParam p) {
            if (!Look.on) return;
            try {
                android.widget.ImageView v = (android.widget.ImageView) p.thisObject;
                android.view.ViewParent box = v.getParent();
                Class<?> k = Hook.field(v.getClass(), "mIconAppearAmount").getDeclaringClass();
                Object sbn = Hook.field(k, "mNotification").get(v);
                String[] glyph = sbn == null ? null : AppGlyphs.BY_PACKAGE.get(((android.service.notification.StatusBarNotification) sbn).getPackageName());
                boolean shelf = box != null && box.getParent() instanceof View
                        && box.getParent().getClass().getName().endsWith("NotificationShelf");
                if (!shelf) {
                    if (glyph == null) return;
                    // Status bar (and lock screen) notification icon: the app's Lucid glyph in ink.
                    Canvas c = (Canvas) p.args[0];
                    float appear = Hook.field(k, "mIconAppearAmount").getFloat(v);
                    if (appear > 0f) {
                        float scale = Hook.field(k, "mIconScale").getFloat(v);
                        int gw = glyph[0].length(), gh = glyph.length;
                        int cell = Math.max(1, (int) (Math.min(v.getWidth(), v.getHeight()) * scale * Math.min(1f, appear)
                                / Math.max(gw, gh)));
                        int x = (v.getWidth() - gw * cell) / 2, y = (v.getHeight() - gh * cell) / 2;
                        paint.setColor(Look.ink);
                        paint.setAlpha(Math.round(255 * Math.min(1f, appear)));
                        c.drawBitmap(GlyphDrawable.mask(glyph), null, new android.graphics.Rect(x, y, x + gw * cell, y + gh * cell), paint);
                        paint.setAlpha(255);
                    }
                    p.setResult(null);
                    return;
                }
                Canvas c = (Canvas) p.args[0];
                float appear = Hook.field(k, "mIconAppearAmount").getFloat(v);
                float scale = Hook.field(k, "mIconScale").getFloat(v);
                float dot = Hook.field(k, "mDotAppearAmount").getFloat(v);
                int w = v.getWidth(), h = v.getHeight();
                paint.setColor(Look.ink);
                android.graphics.drawable.Drawable d = v.getDrawable();
                if (appear > 0f && (d != null || glyph != null)) {
                    android.graphics.Bitmap m = glyph != null ? GlyphDrawable.mask(glyph) : mask(d);
                    int gw = glyph != null ? glyph[0].length() : GRID, gh = glyph != null ? glyph.length : GRID;
                    int cell = Math.max(1, Math.round(Look.px(2) * scale * appear));
                    int x = (w - gw * cell) / 2, y = (h - gh * cell) / 2;
                    paint.setAlpha(Math.round(255 * Math.min(1f, appear)));
                    c.drawBitmap(m, null, new android.graphics.Rect(x, y, x + gw * cell, y + gh * cell), paint);
                }
                if (dot > 0f) {
                    int r = Math.max(Look.px(2), Math.round(Look.px(4) * Math.min(1f, dot)));
                    paint.setAlpha(Math.round(255 * Math.max(0f, Math.min(1f, 2f - dot))));
                    int size = Hook.field(k, "mStatusBarIconSize").getInt(v);
                    int cx = size / 2, cy = h / 2;
                    c.drawRect(cx - r, cy - r, cx + r, cy + r, paint);
                }
                paint.setAlpha(255);
                p.setResult(null);
            } catch (Throwable t) {
                Shade.log(t);
            }
        }

        /** The drawable's shape as a GRID x GRID alpha mask, cells fully on or off. */
        private static android.graphics.Bitmap mask(android.graphics.drawable.Drawable d) {
            android.graphics.Bitmap m = masks.get(d);
            if (m != null) return m;
            int big = GRID * 4;
            android.graphics.Bitmap src = android.graphics.Bitmap.createBitmap(big, big, android.graphics.Bitmap.Config.ARGB_8888);
            Canvas bc = new Canvas(src);
            android.graphics.Rect old = new android.graphics.Rect(d.getBounds());
            d.setBounds(0, 0, big, big);
            d.draw(bc);
            d.setBounds(old);
            int[] px = new int[GRID * GRID];
            for (int gy = 0; gy < GRID; gy++) {
                for (int gx = 0; gx < GRID; gx++) {
                    int sum = 0;
                    for (int yy = 0; yy < 4; yy++)
                        for (int xx = 0; xx < 4; xx++) sum += src.getPixel(gx * 4 + xx, gy * 4 + yy) >>> 24;
                    px[gy * GRID + gx] = sum / 16 >= 110 ? 0xFF000000 : 0;
                }
            }
            src.recycle();
            m = android.graphics.Bitmap.createBitmap(px, GRID, GRID, android.graphics.Bitmap.Config.ARGB_8888).extractAlpha();
            masks.put(d, m);
            return m;
        }
    }

    /** RoundableState: no rounded corners (radius 0), so rows, groups and the shelf stay square. */
    static final class OnRadius extends XC_MethodHook {
        @Override
        protected void beforeHookedMethod(MethodHookParam p) {
            if (Look.on && p.args.length == 1 && p.args[0] instanceof Float) p.args[0] = 0f;
        }

        @Override
        protected void afterHookedMethod(MethodHookParam p) {
            if (!Look.on || p.args.length != 3) return; // the constructor (view, roundable, maxRadius)
            try {
                Hook.field(p.thisObject.getClass(), "maxRadius").setFloat(p.thisObject, 0f);
            } catch (Throwable t) {
                Shade.log(t);
            }
        }
    }

    /** The keypad focus highlight on a notification: a dotted ink ring, like a focused tile. */
    static final class OnRowFocus extends XC_MethodHook {
        @Override
        protected void afterHookedMethod(MethodHookParam p) {
            if (!Look.on) return;
            try {
                View row = (View) p.thisObject;
                int id = Look.app().getResources().getIdentifier("focus_highlight_view", "id", "com.android.systemui");
                View f = id == 0 ? null : row.findViewById(id);
                if (f != null && f.getVisibility() == View.VISIBLE && !(f.getBackground() instanceof FocusRing))
                    f.setBackground(new FocusRing());
            } catch (Throwable t) {
                Shade.log(t);
            }
        }
    }

    static final class FocusRing extends android.graphics.drawable.Drawable {
        private final Paint paint = new Paint();

        @Override
        public void draw(Canvas c) {
            android.graphics.Rect b = getBounds();
            int in = Look.px(6), d = Look.px(2);
            paint.setColor(Look.ink);
            for (int x = b.left + in; x < b.right - in; x += 2 * d) {
                c.drawRect(x, b.top + in, x + d, b.top + in + d, paint);
                c.drawRect(x, b.bottom - in - d, x + d, b.bottom - in, paint);
            }
            for (int y = b.top + in; y < b.bottom - in; y += 2 * d) {
                c.drawRect(b.left + in, y, b.left + in + d, y + d, paint);
                c.drawRect(b.right - in - d, y, b.right - in, y + d, paint);
            }
        }

        @Override
        public void setAlpha(int a) {}

        @Override
        public void setColorFilter(android.graphics.ColorFilter cf) {}

        @Override
        public int getOpacity() {
            return android.graphics.PixelFormat.TRANSLUCENT;
        }
    }

    static final class OnRowUpdated extends XC_MethodHook {
        @Override
        protected void afterHookedMethod(MethodHookParam p) {
            style((View) p.thisObject);
        }
    }

    static final class OnChild extends XC_MethodHook {
        @Override
        protected void afterHookedMethod(MethodHookParam p) {
            if (p.args.length > 0 && p.args[0] instanceof View) style((View) p.args[0]);
        }
    }

    static final class OnHybrid extends XC_MethodHook {
        @Override
        protected void afterHookedMethod(MethodHookParam p) {
            if (p.getResult() instanceof View) style((View) p.getResult());
        }
    }

    static final class OnGroupHeader extends XC_MethodHook {
        @Override
        protected void afterHookedMethod(MethodHookParam p) {
            style((View) p.thisObject);
            if (!Look.on) return;
            // An expanded group's header has its own pale background: let the card's show through.
            for (String f : new String[]{"mNotificationHeader", "mNotificationHeaderLowPriority"}) {
                try {
                    View h = (View) Shade.get(p.thisObject, f);
                    if (h == null) continue;
                    try {
                        h.getClass().getMethod("setHeaderBackgroundDrawable", android.graphics.drawable.Drawable.class)
                                .invoke(h, (Object) null);
                    } catch (NoSuchMethodException ignored) {}
                    h.setBackground(null);
                } catch (Throwable t) {
                    // not a children container (HybridNotificationView.bind also lands here)
                }
            }
        }
    }

    // --- the list's spacing --------------------------------------------------------------

    /** Cards sit inside the inbox window: wider side margins than stock. */
    static final class OnStackPadding extends XC_MethodHook {
        @Override
        protected void afterHookedMethod(MethodHookParam p) {
            if (!Look.on) return;
            try {
                Object s = p.thisObject;
                // The window lines up with settings.exe (22 px from the edge); cards sit 2 + 8 px inside it.
                // updateSidePadding copies mMinimumPaddings each measure (and is inlined: set the source).
                // Half the scrollbar's gutter more each side; OnStackLayout moves the cards left by it.
                Hook.field(s.getClass(), "mMinimumPaddings").setInt(s, Look.px(22 + 2 + INSET + SB_ROOM / 2));
                Hook.field(s.getClass(), "mSidePaddings").setInt(s, Look.px(22 + 2 + INSET + SB_ROOM / 2));
                Hook.field(s.getClass(), "mPaddingBetweenElements").setInt(s, Look.px(GAP));
            } catch (Throwable e) {
                Shade.log(e);
            }
        }
    }

    /**
     * This vendor build sizes each card from the screen width (minus the settings panel's
     * padding), not from the list: take our window's border and inset, and the scrollbar's gutter, off that width.
     */
    static final class OnScreenWidth extends XC_MethodHook {
        @Override
        protected void afterHookedMethod(MethodHookParam p) {
            if (!Look.on || !(p.getResult() instanceof Integer)) return;
            p.setResult((Integer) p.getResult() - 2 * Look.px(2 + INSET) - Look.px(SB_ROOM));
        }
    }

    /** Room above the first card for the window's title bar; 8 px between cards. */
    static final class OnStackGaps extends XC_MethodHook {
        @Override
        protected void afterHookedMethod(MethodHookParam p) {
            if (!Look.on) return;
            try {
                Object a = p.thisObject;
                Hook.field(a.getClass(), "mPaddingBetweenElements").setInt(a, Look.px(GAP));
                // A 14 px gap under settings.exe, then the inbox's border, title bar and inset.
                Hook.field(a.getClass(), "mNotificationScrimPadding")
                        .setFloat(a, Look.px(14 + 2 + WindowBox.TITLE + INSET));
            } catch (Throwable e) {
                Shade.log(e);
            }
        }
    }

    // --- the inbox window ----------------------------------------------------------------

    private static Method actualHeight;


    /** Cards (and the shelf) sit left in the inbox: the scrollbar takes the right of the list. */
    static final class OnStackLayout extends XC_MethodHook {
        @Override
        protected void afterHookedMethod(MethodHookParam p) {
            if (!Look.on) return;
            ViewGroup s = (ViewGroup) p.thisObject;
            int shift = Look.px(SB_ROOM / 2);
            for (int i = 0; i < s.getChildCount(); i++) {
                View c = s.getChildAt(i);
                String n = c.getClass().getSimpleName();
                if (n.equals("ExpandableNotificationRow") || n.equals("NotificationShelf")) c.offsetLeftAndRight(-shift);
            }
        }
    }

    private static final Paint sbPaint = new Paint();
    private static final String[] UP = {"...#...", "..###..", ".#####.", "#######"};
    private static final String[] DOWN = {"#######", ".#####.", "..###..", "...#..."};

    /** The sunken list field (Explorer's list view) and its Win95 scrollbar, under the cards. */
    private static void listField(Canvas c, ViewGroup s, int l, int t, int r, int b) {
        int line = Look.px(2);
        sbPaint.setAntiAlias(false);
        Pix.box(c, sbPaint, l, t, r - l, b - t, Look.WHITE, Look.ink, Look.bevel, false, line, Look.px(2));
        int sb = Look.px(SB), x = r - line - sb, top = t + line, bottom = b - line;
        if (bottom - top < 3 * sb) return;
        upR.set(x, top, x + sb, top + sb);
        downR.set(x, bottom - sb, x + sb, bottom);
        // Track: a checker of paper and bevel, like Win95's dithered scrollbar.
        int cell = Look.px(2);
        Pix.rect(c, sbPaint, Look.WHITE, x, top, sb, bottom - top);
        sbPaint.setColor(Look.bevel);
        for (int yy = top + sb; yy < bottom - sb; yy += cell)
            for (int xx = x + (((yy - top) / cell) % 2) * cell; xx < x + sb; xx += 2 * cell)
                c.drawRect(xx, yy, Math.min(xx + cell, x + sb), Math.min(yy + cell, bottom - sb), sbPaint);
        Pix.rect(c, sbPaint, Look.ink, x - line, top, line, bottom - top);
        // Arrow buttons.
        arrowBox(c, x, top, sb, UP, arrowDown == 1);
        arrowBox(c, x, bottom - sb, sb, DOWN, arrowDown == 2);
        // Thumb: as tall as the visible part of the list, where the list is scrolled to.
        try {
            int range = (Integer) Hook.method(s.getClass(), "getScrollRange").invoke(s);
            if (range <= 0) return;
            int scroll = Hook.field(s.getClass(), "mOwnScrollY").getInt(s);
            int track = bottom - top - 2 * sb, view = b - t;
            int th = Math.max(sb, Math.round(track * view / (float) (view + range)));
            int ty = top + sb + Math.round((track - th) * Math.min(1f, scroll / (float) range));
            Pix.box(c, sbPaint, x, ty, sb, th, Look.ground, Look.ink, Look.bevel, true, line, Look.px(2));
        } catch (Throwable e) {
            Shade.log(e);
        }
    }

    private static void arrowBox(Canvas c, int x, int y, int sb, String[] g, boolean down) {
        int line = Look.px(2), cell = Look.px(2), o = down ? Look.px(1) : 0;
        Pix.box(c, sbPaint, x, y, sb, sb, Look.ground, Look.ink, Look.bevel, !down, line, Look.px(2));
        int gw = Pix.gridW(g) * cell, gh = g.length * cell;
        Pix.grid(c, sbPaint, g, x + (sb - gw) / 2 + o, y + (sb - gh) / 2 + o, cell, Look.ink, Look.ink, null);
    }

    // The scrollbar's arrow buttons: a tap scrolls the list half a screen.
    private static final Rect upR = new Rect(), downR = new Rect();
    private static java.lang.ref.WeakReference<ViewGroup> list;
    private static int arrowDown;
    /** Canvas save count while the cards are clipped to the list field, or -1. */
    private static int clipSave = -1;

    /** A touch on the notification list: true when it was on a scrollbar arrow, else null. */
    static Boolean listTouch(Object view, android.view.MotionEvent ev) {
        ViewGroup s = list == null ? null : list.get();
        if (s == null || s != view) return null;
        int x = Math.round(ev.getX()), y = Math.round(ev.getY());
        int hit = upR.contains(x, y) ? 1 : downR.contains(x, y) ? 2 : 0;
        switch (ev.getActionMasked()) {
            case android.view.MotionEvent.ACTION_DOWN:
                if (hit == 0) return null;
                arrowDown = hit;
                s.invalidate();
                return true;
            case android.view.MotionEvent.ACTION_UP:
            case android.view.MotionEvent.ACTION_CANCEL: {
                if (arrowDown == 0) return null;
                int was = arrowDown;
                arrowDown = 0;
                s.invalidate();
                if (ev.getActionMasked() == android.view.MotionEvent.ACTION_UP && hit == was) scroll(s, was == 1 ? -1 : 1);
                return true;
            }
            default:
                return arrowDown != 0 ? Boolean.TRUE : null;
        }
    }

    private static void scroll(ViewGroup s, int dir) {
        try {
            int range = (Integer) Hook.method(s.getClass(), "getScrollRange").invoke(s);
            int now = Hook.field(s.getClass(), "mOwnScrollY").getInt(s);
            int to = Math.max(0, Math.min(range, now + dir * s.getHeight() / 2));
            java.lang.reflect.Method m = s.getClass().getDeclaredMethod("setOwnScrollY", int.class);
            m.setAccessible(true);
            m.invoke(s, to);
            s.invalidate();
        } catch (Throwable e) {
            Shade.log(e);
        }
    }

    /** Before the list draws its cards: the inbox window around the visible ones. */
    static final class OnStackDraw extends XC_MethodHook {
        @Override
        protected void afterHookedMethod(MethodHookParam p) {
            if (clipSave < 0) return;
            ((Canvas) p.args[0]).restoreToCount(clipSave);
            clipSave = -1;
        }

        @Override
        protected void beforeHookedMethod(MethodHookParam p) {
            if (!Look.on) return;
            inbox.clearHits();
            upR.setEmpty();
            downR.setEmpty();
            if (!Shade.shadeState()) return;
            try {
                ViewGroup s = (ViewGroup) p.thisObject;
                inbox.owner = s;
                if (list == null || list.get() != s) list = new java.lang.ref.WeakReference<>(s);
                float top = Float.MAX_VALUE, bottom = -1;
                int left = Integer.MAX_VALUE, right = -1, n = 0;
                for (int i = 0; i < s.getChildCount(); i++) {
                    View c = s.getChildAt(i);
                    if (c.getVisibility() != View.VISIBLE || c.getAlpha() == 0f || c.getTranslationX() != 0f) continue;
                    String kind = c.getClass().getSimpleName();
                    boolean shelf = kind.equals("NotificationShelf");
                    if (!shelf && !kind.equals("ExpandableNotificationRow")) continue;
                    if (actualHeight == null || !actualHeight.getDeclaringClass().isInstance(c)) {
                        actualHeight = Hook.method(c.getClass(), "getActualHeight");
                    }
                    int h = (Integer) actualHeight.invoke(c);
                    if (h <= 0) continue;
                    float y = c.getY();
                    top = Math.min(top, y);
                    bottom = Math.max(bottom, y + h);
                    left = Math.min(left, c.getLeft());
                    right = Math.max(right, c.getRight());
                    if (!shelf) n++; // the shelf is inside the window, but not a notification
                }
                if (n == 0) return;
                int edge = Look.px(2 + INSET);
                inbox.badge = n + " new";
                int room = Look.px(SB_ROOM);
                // A list longer than the screen: the window ends at the screen's bottom (scrollbar
                // arrows in view) and the cards past it are cut at the list field.
                int maxBottom = s.getHeight() - Look.px(10) - edge - Look.px(WindowBox.SHADOW);
                boolean cut = bottom > maxBottom;
                if (cut) bottom = maxBottom;
                inbox.setBounds(left - edge, Math.round(top) - edge - Look.px(WindowBox.TITLE),
                        right + room + edge + Look.px(WindowBox.SHADOW), Math.round(bottom) + edge + Look.px(WindowBox.SHADOW));
                inbox.draw((Canvas) p.args[0]);
                int in = Look.px(INSET);
                listField((Canvas) p.args[0], s, left - in, Math.round(top) - in, right + room + in, Math.round(bottom) + in);
                if (cut) {
                    Canvas c = (Canvas) p.args[0];
                    clipSave = c.save();
                    c.clipRect(0, 0, s.getWidth(), Math.round(bottom) + in - Look.px(2));
                }
            } catch (Throwable e) {
                Shade.log(e);
            }
        }
    }

    // --- footer --------------------------------------------------------------------------

    /** Manage and Clear all: bevel buttons (paper and accent) in Pixelify Sans. */
    static final class OnFooter extends XC_MethodHook {
        @Override
        protected void afterHookedMethod(MethodHookParam p) {
            if (!Look.on) return;
            try {
                Object f = p.thisObject;
                button((TextView) Shade.get(f, "mManageButton"), false);
                button((TextView) Shade.get(f, "mClearAllButton"), true);
            } catch (Throwable e) {
                Shade.log(e);
            }
        }
    }

    private static void button(TextView b, boolean accent) {
        if (b == null) return;
        ButtonBox box = new ButtonBox();
        box.accent = accent;
        b.setBackground(box);
        Shade.header(b, Look.title);
        b.setTextSize(TypedValue.COMPLEX_UNIT_PX, Look.px(24));
        b.setAllCaps(false);
        int padX = Look.px(20);
        b.setPadding(padX, b.getPaddingTop(), padX, b.getPaddingBottom());
    }

    private Notifs() {}
}
