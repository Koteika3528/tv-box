package dev.kotik.tv;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

/** One glass tile: icon on a rounded field, name under it. Draws itself, so that focus fades in and out without new layouts. */
final class Tile extends View {
    private static final float W = 180, H = 113, STEP = 194, R = 20;
    private static Bitmap glow;
    private static int pad;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), back = new Paint(Paint.ANTI_ALIAS_FLAG), bmp = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private Bitmap icon;
    private Drawable glyph;
    private String name = "", fit = "";
    private float f;
    private ValueAnimator move;

    Tile(Context c) {
        super(c);
        setFocusable(true);
        setClickable(true);
        setDefaultFocusHighlightEnabled(false);
        text.setColor(Color.WHITE);
        text.setTextSize(px(20));
        text.setTypeface(Typeface.create(Typeface.create("sans-serif", Typeface.NORMAL), 450, false));
        text.setTextAlign(Paint.Align.CENTER);
        text.setShadowLayer(px(5), 0, px(1), 0xCC000000);
        back.setShader(new LinearGradient(0, 0, 0, px(H), 0xF24A7BAD, 0xF22B4B73, Shader.TileMode.CLAMP));
    }

    private int px(float u) { return Ui.px(getContext(), u); }

    Tile set(String label, Drawable d) {
        name = fit = label;
        setContentDescription(label);
        if (d instanceof Ui.Glyph) { glyph = d; int s = px(58); d.setBounds(0, 0, s, s); }
        else icon = picture(d);
        return this;
    }

    String name() { return name; }

    /** The maker's icon with our corners, painted once. */
    private Bitmap picture(Drawable d) {
        int s = px(66);
        Bitmap b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Path q = new Path();
        q.addRoundRect(0, 0, s, s, s * .24f, s * .24f, Path.Direction.CW);
        Bitmap in = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas k = new Canvas(in);
        int o = Math.round(s * .25f);
        if (d instanceof AdaptiveIconDrawable a) {
            for (Drawable l : new Drawable[]{a.getBackground(), a.getForeground()}) if (l != null) { l.setBounds(-o, -o, s + o, s + o); l.draw(k); }
        } else { d.setBounds(0, 0, s, s); d.draw(k); }
        Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
        t.setShader(new BitmapShader(in, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        c.drawPath(q, t);
        return b;
    }

    @Override protected void onMeasure(int ws, int hs) {
        setMeasuredDimension(px(STEP), px(H + 60));
        fit = TextUtils.ellipsize(name, text, px(STEP - 14), TextUtils.TruncateAt.END).toString();
    }

    @Override protected void onFocusChanged(boolean on, int dir, Rect from) {
        super.onFocusChanged(on, dir, from);
        if (move != null) move.cancel();
        move = ValueAnimator.ofFloat(f, on ? 1 : 0).setDuration(on ? 240 : 280);
        move.setInterpolator(Ui.EASE);
        move.addUpdateListener(a -> { f = (float) a.getAnimatedValue(); invalidate(); });
        move.start();
    }

    private void makeGlow() {
        pad = px(18);
        glow = Bitmap.createBitmap(px(W) + 2 * pad, px(H) + 2 * pad, Bitmap.Config.ARGB_8888);
        Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
        q.setColor(0xB38CC4FF);
        q.setMaskFilter(new BlurMaskFilter(pad * .8f, BlurMaskFilter.Blur.OUTER));
        new Canvas(glow).drawRoundRect(pad, pad, pad + px(W), pad + px(H), px(R), px(R), q);
    }

    @Override protected void onDraw(Canvas c) {
        float w = px(W), h = px(H), x = (getWidth() - w) / 2, y = px(8), z = 1 + .06f * f, rad = px(R);
        int n = c.save();
        c.translate(x, y);
        c.scale(z, z, w / 2, h / 2);
        r.set(0, 0, w, h);
        if (f > 0) {
            if (glow == null || glow.getWidth() != (int) w + 2 * pad) makeGlow();
            bmp.setAlpha(Math.round(255 * f));
            c.drawBitmap(glow, -pad, -pad, bmp);
            bmp.setAlpha(255);
        }
        p.setStyle(Paint.Style.FILL);
        p.setColor(Ui.fill());
        p.setAlpha(Math.round(p.getAlpha() * (1 - f)));
        c.drawRoundRect(r, rad, rad, p);
        if (f > 0) { back.setAlpha(Math.round(255 * f)); c.drawRoundRect(r, rad, rad, back); }
        float line = Math.max(1.5f, px(1)) * (1 + 1.6f * f);
        r.inset(line / 2, line / 2);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(line);
        p.setColor(Color.WHITE);
        p.setAlpha(Math.round(0x52 + (255 - 0x52) * f));
        c.drawRoundRect(r, rad - line / 2, rad - line / 2, p);
        if (glyph != null) { int s = glyph.getBounds().width(); c.translate((w - s) / 2, (h - s) / 2); glyph.draw(c); }
        else if (icon != null) c.drawBitmap(icon, (w - icon.getWidth()) / 2, (h - icon.getHeight()) / 2, bmp);
        c.restoreToCount(n);
        c.drawText(fit, getWidth() / 2f, y + h + px(36), text);
    }
}
