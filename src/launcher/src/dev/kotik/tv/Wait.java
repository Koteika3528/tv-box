package dev.kotik.tv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;

/**
 * The one waiting bar of the box: thin grey line, white pill running left to right. With a known share it fills instead.
 * The same curve is in tools/waitbar.py (system overlay, start-up animation). Draws only itself and only while it is seen.
 */
final class Wait extends View {
    static final int CYCLE = 1500, SEEN = 1170;
    /** ms, tail %, front % */
    private static final float[][] K = {{0, 0, 2}, {270, 2, 5}, {430, 5, 11}, {600, 11, 22}, {770, 25, 47}, {870, 34, 60},
        {950, 49, 93}, {1000, 75, 99.5f}, {1050, 88, 100}, {1100, 95, 100}, {1150, 98, 100}, {1170, 99, 100}};
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG), pill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float share = -1, shown = -1;
    private long start, last;

    Wait(Context c) {
        super(c);
        line.setColor(0x8CFFFFFF);
        pill.setColor(0xFFFAFAFA);
    }

    static int height(Context c) { return Ui.px(c, 12); }

    /** 0..100, or -1 when nobody knows how long it takes. */
    void set(float percent) {
        if (percent == share) return;
        if (percent < 0) start = 0;
        if (share < 0) shown = percent;
        share = percent;
        invalidate();
    }

    @Override public void onVisibilityAggregated(boolean on) {
        super.onVisibilityAggregated(on);
        start = 0;
        if (on) invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), m = getHeight() / 2f, t = Ui.px(getContext(), 4) / 2f, r = Ui.px(getContext(), 10) / 2f;
        c.drawRoundRect(0, m - t, w, m + t, t, t, line);
        long now = SystemClock.uptimeMillis();
        if (share >= 0) {
            shown += (share - shown) * Math.min(1, (now - last) / 180f);
            if (Math.abs(share - shown) < .1f) shown = share; else postInvalidateOnAnimation();
            last = now;
            c.drawRoundRect(0, m - r, Math.max(2 * r, w * shown / 100), m + r, r, r, pill);
            return;
        }
        if (start == 0) start = now;
        float at = (now - start) % CYCLE;
        if (at >= SEEN) { postInvalidateDelayed(CYCLE - (long) at); return; }   // nothing moves until the next run
        int i = 1;
        while (K[i][0] < at) i++;
        float f = (at - K[i - 1][0]) / (K[i][0] - K[i - 1][0]);
        float a = w * (K[i - 1][1] + (K[i][1] - K[i - 1][1]) * f) / 100, b = w * (K[i - 1][2] + (K[i][2] - K[i - 1][2]) * f) / 100;
        if (b - a < 2 * r) { b = Math.max(b, 2 * r); a = b - 2 * r; }
        c.drawRoundRect(a, m - r, b, m + r, r, r, pill);
        postInvalidateOnAnimation();
    }
}
