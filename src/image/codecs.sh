#!/system/bin/sh
# Video up to 1080p, no AV1: this chip decodes AV1 only with the CPU. YouTube then takes VP9, which the chip can do itself.
# Vendor lists are edited in mk.d/run.sh; the software codecs live in an APEX, so their list is replaced here before media services start.
mkdir -p /data/tv; chmod 711 /data/tv
# picture size chosen in quick settings (update.sh, screen); 1080p is set in tv.rc
[ "$(cat /data/tv/screen 2>/dev/null)" = 4k ] && setprop debug.drm.mode.force 3840x2160@60
for f in /apex/com.android.media.swcodec/etc/media_codecs*.xml; do
  [ -f $f ] || continue
  n=/data/tv/$(basename $f)
  sed -E -e '/<MediaCodec [^>]*video\/av01/,/<\/MediaCodec>/d' -e '/name="size"/s/max="(2048|3840|4080|4096|8192)x[0-9]+"/max="1920x1920"/' $f > $n
  chmod 644 $n; chcon u:object_r:system_file:s0 $n; mount -o bind $n $f
done
