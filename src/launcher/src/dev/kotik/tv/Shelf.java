package dev.kotik.tv;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

/** Tiles in lines: a new line when the screen is full. */
final class Shelf extends ViewGroup {
    private int cols = 1, cw, ch;

    Shelf(Context c) { super(c); setClipChildren(false); setClipToPadding(false); }

    @Override protected void onMeasure(int ws, int hs) {
        int n = getChildCount();
        cw = ch = 0;
        for (int i = 0; i < n; i++) {
            View v = getChildAt(i);
            v.measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED);
            cw = Math.max(cw, v.getMeasuredWidth());
            ch = Math.max(ch, v.getMeasuredHeight());
        }
        cols = cw == 0 ? 1 : Math.max(1, MeasureSpec.getSize(ws) / cw);
        setMeasuredDimension(cols * cw, (n + cols - 1) / cols * ch);
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        for (int i = 0; i < getChildCount(); i++) {
            int x = i % cols * cw, y = i / cols * ch;
            getChildAt(i).layout(x, y, x + cw, y + ch);
        }
    }

    /** Left and right stay in the line; up and down go line by line before they leave the shelf. */
    @Override public View focusSearch(View from, int dir) {
        int i = indexOfChild(from), n = getChildCount();
        if (i < 0) return super.focusSearch(from, dir);
        switch (dir) {
            case FOCUS_LEFT: return i % cols == 0 ? from : getChildAt(i - 1);
            case FOCUS_RIGHT: return i % cols == cols - 1 || i == n - 1 ? from : getChildAt(i + 1);
            case FOCUS_UP: return i >= cols ? getChildAt(i - cols) : super.focusSearch(from, dir);
            case FOCUS_DOWN: return i / cols < (n - 1) / cols ? getChildAt(Math.min(i + cols, n - 1)) : super.focusSearch(from, dir);
            default: return super.focusSearch(from, dir);
        }
    }
}
