import android.graphics.ImageFormat;
import android.media.*;
import android.os.*;
import java.nio.ByteBuffer;

/** Decoding speed without a window: Dec FILE [seconds]. app_process, no screen needed. */
public class Dec {
    public static void main(String[] a) throws Exception {
        MediaExtractor x = new MediaExtractor(); x.setDataSource(a[0]);
        int t = 0; while (!x.getTrackFormat(t).getString("mime").startsWith("video/")) t++;
        MediaFormat f = x.getTrackFormat(t); x.selectTrack(t);
        HandlerThread h = new HandlerThread("i"); h.start();
        int[] got = {0};
        ImageReader r = ImageReader.newInstance(f.getInteger("width"), f.getInteger("height"), ImageFormat.PRIVATE, 4, android.hardware.HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE);
        r.setOnImageAvailableListener(q -> { Image i = q.acquireLatestImage(); if (i != null) { i.close(); got[0]++; } }, new Handler(h.getLooper()));
        String name = new MediaCodecList(MediaCodecList.REGULAR_CODECS).findDecoderForFormat(f);
        MediaCodec c = MediaCodec.createByCodecName(name);
        c.configure(f, r.getSurface(), null, 0); c.start();
        MediaCodec.BufferInfo b = new MediaCodec.BufferInfo();
        long s = SystemClock.elapsedRealtime(), end = s + 1000L * (a.length > 1 ? Integer.parseInt(a[1]) : 6), first = 0; int out = 0;
        while (SystemClock.elapsedRealtime() < end) {
            int i = c.dequeueInputBuffer(0);
            if (i >= 0) { ByteBuffer q = c.getInputBuffer(i); int n = x.readSampleData(q, 0); if (n < 0) { x.seekTo(0, 0); n = x.readSampleData(q, 0); } c.queueInputBuffer(i, 0, n, out * 1000L, 0); x.advance(); }
            int o = c.dequeueOutputBuffer(b, 5000);
            if (o >= 0) { c.releaseOutputBuffer(o, true); if (out++ == 0) first = SystemClock.elapsedRealtime(); }
        }
        System.out.printf("%s %s %dx%d: %.1f frames/s, shown %d of %d%n", a[0].replaceAll(".*/", ""), name, f.getInteger("width"), f.getInteger("height"), (out - 1) * 1000f / (end - first), got[0], out);
        System.exit(0);
    }
}
