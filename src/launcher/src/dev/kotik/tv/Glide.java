package dev.kotik.tv;

import android.animation.ObjectAnimator;
import android.content.Context;
import android.graphics.Rect;
import android.view.View;
import android.widget.ScrollView;

/** Scrolling that follows the focus. The stock one jumps when keys come faster than every 250 ms. */
final class Glide {
    private Glide() {}
    private static final int MS = 380;

    static final class Page extends ScrollView {
        private ObjectAnimator move;
        Page(Context c) { super(c); setVerticalScrollBarEnabled(false); setFocusable(false); setOverScrollMode(OVER_SCROLL_NEVER); }

        @Override protected int computeScrollDeltaToGetChildRectOnScreen(Rect r) { return 0; }

        @Override public void requestChildFocus(View child, View focused) {
            super.requestChildFocus(child, focused);
            post(() -> {
                if (getChildCount() == 0 || !focused.isFocused()) return;
                Rect r = new Rect(0, 0, focused.getWidth(), focused.getHeight());
                offsetDescendantRectToMyCoords(focused, r);
                int to = r.bottom < getHeight() * .8f ? 0 : r.centerY() - getHeight() * 6 / 10;
                move = go(this, move, "scrollY", getScrollY(), Math.max(0, Math.min(to, getChildAt(0).getHeight() - getHeight())));
            });
        }
    }

    /** The bottom line of tiles: moves sideways only as far as needed to show the one in focus and a piece of the next. */
    static final class Line extends android.widget.HorizontalScrollView {
        private ObjectAnimator move;
        Line(Context c) { super(c); setHorizontalScrollBarEnabled(false); setFocusable(false); setOverScrollMode(OVER_SCROLL_NEVER); setClipChildren(false); setClipToPadding(false); }

        @Override protected int computeScrollDeltaToGetChildRectOnScreen(Rect r) { return 0; }

        @Override public void requestChildFocus(View child, View focused) {
            super.requestChildFocus(child, focused);
            post(() -> {
                if (getChildCount() == 0 || !focused.isFocused()) return;
                int l = focused.getLeft(), r = focused.getRight(), w = getWidth(), more = focused.getWidth() / 2, at = getScrollX(), end = getChildAt(0).getWidth() - w;
                int to = l - more < at ? l - more : r + more > at + w ? r + more - w : at;
                if (l < focused.getWidth()) to = 0;
                move = go(this, move, "scrollX", at, Math.max(0, Math.min(to, end)));
            });
        }
    }

    private static ObjectAnimator go(View v, ObjectAnimator old, String what, int from, int to) {
        if (old != null) old.cancel();
        if (from == to) return null;
        ObjectAnimator a = ObjectAnimator.ofInt(v, what, from, to);
        a.setDuration(MS);
        a.setInterpolator(Ui.EASE);
        a.start();
        return a;
    }
}
