package com.kawaii95.systembar;

import android.content.res.Resources;
import android.graphics.Canvas;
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

    static final WindowBox inbox = new WindowBox("inbox", 2);

    static void install(ClassLoader cl) {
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
        if (!(v.getBackground() instanceof IconBox)) v.setBackground(new IconBox());
        v.setColorFilter(Look.ink);
        v.setImageTintList(android.content.res.ColorStateList.valueOf(Look.ink));
    }

    /** A 2 px ink square filled with bar1. */
    static final class IconBox extends android.graphics.drawable.Drawable {
        private final Paint paint = new Paint();

        @Override
        public void draw(Canvas c) {
            android.graphics.Rect b = getBounds();
            Pix.box(c, paint, b.left, b.top, b.width(), b.height(), Look.bar1, Look.ink, 0, true, Look.px(2), 0);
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
                Hook.field(s.getClass(), "mMinimumPaddings").setInt(s, Look.px(22 + 2 + INSET));
                Hook.field(s.getClass(), "mSidePaddings").setInt(s, Look.px(22 + 2 + INSET));
                Hook.field(s.getClass(), "mPaddingBetweenElements").setInt(s, Look.px(GAP));
            } catch (Throwable e) {
                Shade.log(e);
            }
        }
    }

    /**
     * This vendor build sizes each card from the screen width (minus the settings panel's
     * padding), not from the list: take our window's border and inset off that width.
     */
    static final class OnScreenWidth extends XC_MethodHook {
        @Override
        protected void afterHookedMethod(MethodHookParam p) {
            if (!Look.on || !(p.getResult() instanceof Integer)) return;
            p.setResult((Integer) p.getResult() - 2 * Look.px(2 + INSET));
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


    /** Before the list draws its cards: the inbox window around the visible ones. */
    static final class OnStackDraw extends XC_MethodHook {
        @Override
        protected void beforeHookedMethod(MethodHookParam p) {
            if (!Look.on || !Shade.shadeState()) return;
            try {
                ViewGroup s = (ViewGroup) p.thisObject;
                float top = Float.MAX_VALUE, bottom = -1;
                int left = Integer.MAX_VALUE, right = -1, n = 0;
                for (int i = 0; i < s.getChildCount(); i++) {
                    View c = s.getChildAt(i);
                    if (c.getVisibility() != View.VISIBLE || c.getAlpha() == 0f || c.getTranslationX() != 0f) continue;
                    if (!c.getClass().getSimpleName().equals("ExpandableNotificationRow")) continue;
                    if (actualHeight == null) {
                        actualHeight = Hook.method(c.getClass(), "getActualHeight");
                    }
                    int h = (Integer) actualHeight.invoke(c);
                    if (h <= 0) continue;
                    float y = c.getY();
                    top = Math.min(top, y);
                    bottom = Math.max(bottom, y + h);
                    left = Math.min(left, c.getLeft());
                    right = Math.max(right, c.getRight());
                    n++;
                }
                if (n == 0) return;
                int edge = Look.px(2 + INSET);
                inbox.badge = n + " new";
                inbox.setBounds(left - edge, Math.round(top) - edge - Look.px(WindowBox.TITLE),
                        right + edge + Look.px(WindowBox.SHADOW), Math.round(bottom) + edge + Look.px(WindowBox.SHADOW));
                inbox.draw((Canvas) p.args[0]);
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
