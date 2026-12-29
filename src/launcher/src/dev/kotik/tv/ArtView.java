package dev.kotik.tv;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Still picture behind everything: the first frame of the video, so that one turns into the other without a jump. */
final class ArtView extends View {
    private static Bitmap art;
    private final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Rect to = new Rect();

    ArtView(Context c) {
        super(c);
        if (art == null) art = BitmapFactory.decodeFile("/system/etc/tv/wallpaper.jpg");
    }

    @Override protected void onDraw(Canvas c) {
        to.set(0, 0, getWidth(), getHeight());
        if (art != null) c.drawBitmap(art, null, to, p); else c.drawColor(0xFF0A1428);
    }
}
