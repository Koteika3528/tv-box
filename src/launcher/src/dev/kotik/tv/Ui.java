package dev.kotik.tv;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.PathParser;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.TextView;

/** Shared look: almost clear glass with a thin light line; what is in focus is denser, blue, with a white line. Sizes are in units of 1/1280 of the width. */
final class Ui {
    /** Russian on a Russian system, English everywhere else. */
    static String t(String ru, String en) { return java.util.Locale.getDefault().getLanguage().equals("ru") ? ru : en; }

    static final int LINE2 = 0xFF4A4A52, MUTED = 0xFFA6A6AD, BLUE = 0xFF3D9BFF;

    static final String GEAR = "M12 9a3 3 0 1 0 0 6a3 3 0 0 0 0 -6zM10.37 5.19L10.55 2.71A9.4 9.4 0 0 1 13.45 2.71L13.63 5.19A7.0 7.0 0 0 1 15.66 6.03L17.54 4.41A9.4 9.4 0 0 1 19.59 6.46L17.97 8.34A7.0 7.0 0 0 1 18.81 10.37L21.29 10.55A9.4 9.4 0 0 1 21.29 13.45L18.81 13.63A7.0 7.0 0 0 1 17.97 15.66L19.59 17.54A9.4 9.4 0 0 1 17.54 19.59L15.66 17.97A7.0 7.0 0 0 1 13.63 18.81L13.45 21.29A9.4 9.4 0 0 1 10.55 21.29L10.37 18.81A7.0 7.0 0 0 1 8.34 17.97L6.46 19.59A9.4 9.4 0 0 1 4.41 17.54L6.03 15.66A7.0 7.0 0 0 1 5.19 13.63L2.71 13.45A9.4 9.4 0 0 1 2.71 10.55L5.19 10.37A7.0 7.0 0 0 1 6.03 8.34L4.41 6.46A9.4 9.4 0 0 1 6.46 4.41L8.34 6.03A7.0 7.0 0 0 1 10.37 5.19z";
    static final String WIFI = "M3 9a13 13 0 0 1 18 0M6 12.5a8.5 8.5 0 0 1 12 0M9 16a4 4 0 0 1 6 0M12 19.5h0.01";
    static final String BT = "M7 8l10 8l-5 4V4l5 4l-10 8";
    static final String TIME = "M12 4a8 8 0 1 0 0 16a8 8 0 0 0 0 -16zM12 8v4l3 2";
    static final String HDMI = "M3 8h18v5l-3 3H6l-3 -3zM7 11h10";
    static final String JACK = "M9 10h6v10H9zM10 10V6h4v4M12 6V3";
    static final String USB = "M12 3v13M12 3l-2 3M12 3l2 3M7 9v3l5 3M17 8v3l-5 3M12 16a2 2 0 1 0 0 4a2 2 0 0 0 0 -4z";
    static final String LAN = "M4 5h16v11h-3v3H7v-3H4zM8 5v4M10.7 5v4M13.3 5v4M16 5v4";
    static final String MOON = "M20 14.5A8.5 8.5 0 0 1 9.5 4a8.5 8.5 0 1 0 10.5 10.5z";
    static final String SCREEN = "M3 5h18v12H3zM9 20.5h6";
    static final String GO = "M9 6l6 6l-6 6";
    static final String GRID = "M6 6h0.01M12 6h0.01M18 6h0.01M6 12h0.01M12 12h0.01M18 12h0.01M6 18h0.01M12 18h0.01M18 18h0.01";
    static final String PLAY = "M4 6.5a2 2 0 0 1 2 -2h12a2 2 0 0 1 2 2v11a2 2 0 0 1 -2 2H6a2 2 0 0 1 -2 -2zM10 9l5 3l-5 3z";
    static final String VOL = "M4 10v4h4l5 4V6L8 10zM16 9q2 3 0 6M18.5 6.5q4 5.5 0 11";
    static final String OFF = "M12 3v8M7 6a8 8 0 1 0 10 0";
    static final String UPDATE = "M12 4v11M8 11l4 4l4 -4M5 20h14";
    static final String REMOTE = "M8 3h8v18H8zM12 7h0.01M10 11h4M10 14h4";

    /** Fast start, long soft stop. */
    static final android.view.animation.Interpolator EASE = new android.view.animation.PathInterpolator(.2f, 0, 0, 1);

    private Ui() {}

    /** Views come up one after another when a screen opens. */
    static void appear(View... v) {
        for (int i = 0; i < v.length; i++) {
            v[i].setAlpha(0);
            v[i].setTranslationY(px(v[i].getContext(), 26));
            v[i].animate().alpha(1).translationY(0).setStartDelay(60L * i).setDuration(480).setInterpolator(EASE).start();
        }
    }

    static int px(Context c, float u) {
        return Math.round(u * c.getResources().getDisplayMetrics().widthPixels / 1280f);
    }

    static GradientDrawable box(Context c, int fill, int line, float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(px(c, radius));
        if (line != 0) d.setStroke(Math.max(1, px(c, 1.5f)), line);
        return d;
    }

    /** How dense a tile is when nobody looks at it: 0 clear, 1 light glass, 2 dark glass as in the concept. */
    static int glass() { return android.os.SystemProperties.getInt("persist.tv.glass", 1); }
    static int fill() { int g = glass(); return g == 0 ? 0x0AFFFFFF : g == 1 ? 0x40101C30 : 0x8C101C30; }
    static final int EDGE = 0x47FFFFFF, SKY = 0xFFA5D8FF, DEEP = 0xFF1B3A5E, NAVY = 0xFF16243A;

    static GradientDrawable lit(Context c, float radius) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xE64A7BAD, 0xE62B4B73});
        d.setCornerRadius(px(c, radius));
        d.setStroke(Math.max(2, px(c, 2.4f)), Color.WHITE);
        return d;
    }

    /** Blue glass when focused, otherwise almost clear (a little blue when "activated"). */
    static StateListDrawable button(Context c, float radius) {
        StateListDrawable s = new StateListDrawable();
        s.setEnterFadeDuration(140);
        s.setExitFadeDuration(220);
        s.addState(new int[]{android.R.attr.state_focused}, lit(c, radius));
        s.addState(new int[]{android.R.attr.state_activated}, box(c, 0x593D7DB8, 0x99A5D8FF, radius));
        s.addState(new int[]{}, box(c, 0x1FFFFFFF, 0x24FFFFFF, radius));
        return s;
    }

    static ColorStateList ink() { return ColorStateList.valueOf(Color.WHITE); }

    /** Keeps text readable on any wallpaper. */
    static <T extends TextView> T shade(T t) { t.setShadowLayer(px(t.getContext(), 5), 0, px(t.getContext(), 1), 0xB3000000); return t; }

    static TextView text(Context c, String s, float size, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextColor(Color.WHITE);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(c, size));
        t.setTypeface(Typeface.create(Typeface.create("sans-serif", Typeface.NORMAL), bold ? 600 : 400, false));
        t.setIncludeFontPadding(false);
        return t;
    }

    static TextView action(Context c, String icon, String label, float h, float radius) {
        TextView t = text(c, label, 18, true);
        t.setTextColor(ink());
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(px(c, icon != null && label.isEmpty() ? 14 : 20), 0, px(c, icon != null && label.isEmpty() ? 14 : 20), 0);
        t.setMinHeight(px(c, h));
        t.setBackground(button(c, radius));
        if (icon != null) {
            icon(t, icon, 24);
            t.setCompoundDrawablePadding(px(c, label.isEmpty() ? 0 : 10));
        }
        t.setFocusable(true);
        t.setClickable(true);
        t.setDefaultFocusHighlightEnabled(false);
        lift(t, 1.05f);
        return t;
    }

    static void icon(TextView t, String path, float size) {
        Glyph g = new Glyph(path, t.getTextColors());
        int s = px(t.getContext(), size);
        g.setBounds(0, 0, s, s);
        t.setCompoundDrawablesRelative(g, null, null, null);
    }

    static void lift(View v, float scale) {
        v.setOnFocusChangeListener((x, on) -> x.animate().scaleX(on ? scale : 1).scaleY(on ? scale : 1).setDuration(on ? 260 : 200).setInterpolator(EASE).start());
    }

    /** Line icon on a 24x24 grid that follows the text colour of its view. */
    static final class Glyph extends android.graphics.drawable.Drawable {
        private final Path path;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private ColorStateList ink;

        Glyph(String d, ColorStateList ink) {
            path = PathParser.createPathFromPathData(d);
            this.ink = ink;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.8f);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            p.setColor(ink.getDefaultColor());
        }

        void tint(int c) { ink = ColorStateList.valueOf(c); p.setColor(c); invalidateSelf(); }

        @Override public boolean isStateful() { return true; }

        @Override protected boolean onStateChange(int[] state) {
            p.setColor(ink.getColorForState(state, ink.getDefaultColor()));
            invalidateSelf();
            return true;
        }

        @Override public void draw(Canvas c) {
            int n = c.save();
            c.translate(getBounds().left, getBounds().top);
            c.scale(getBounds().width() / 24f, getBounds().height() / 24f);
            c.drawPath(path, p);
            c.restoreToCount(n);
        }

        @Override public void setAlpha(int a) { p.setAlpha(a); }
        @Override public void setColorFilter(android.graphics.ColorFilter f) { p.setColorFilter(f); }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
        @Override public int getIntrinsicWidth() { return getBounds().isEmpty() ? 96 : getBounds().width(); }
        @Override public int getIntrinsicHeight() { return getBounds().isEmpty() ? 96 : getBounds().height(); }
    }
}
