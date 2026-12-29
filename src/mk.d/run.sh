# our files; sourced by mkimg.sh (put, con, ctx, S, W, K, P are defined there)
I=$P/image
put $W/irmapd $S/bin/irmapd 755 system_file
put $W/tvstat $S/bin/tvstat 755 system_file
put $W/tvwatch $S/bin/tvwatch 755 system_file
put $W/tvkeys $S/bin/tvkeys 755 system_file
put $W/tvdial $S/bin/tvdial 755 system_file
put $W/bootanimation.zip $S/product/media/bootanimation.zip 644
# your own video, see tools/wallpaper.sh; without it the background is plain dark blue
for f in wall.mp4:wallpaper.mp4 wall.jpg:wallpaper.jpg wall4k.mp4:wallpaper4k.mp4; do [ ! -f $W/wp/${f%:*} ] || put $W/wp/${f%:*} $S/etc/tv/${f#*:} 644; done
put $W/wp/test-h264.mp4 $S/etc/tv/test-h264.mp4 644
put $W/wp/test-vp9.webm $S/etc/tv/test-vp9.webm 644
for f in audio boot lib update guard google abi codecs perf; do put $I/$f.sh $S/etc/tv/$f.sh 755; done
# a plain keyboard has no volume keys: F10 mute, F11 quieter, F12 louder
sed -E 's/^(key 68 +)F10/\1VOLUME_MUTE/; s/^(key 87 +)F11/\1VOLUME_DOWN/; s/^(key 88 +)F12/\1VOLUME_UP/; s/^(key 28 +)DPAD_CENTER/\1ENTER/' $S/usr/keylayout/Generic.kl > $W/Generic.kl; put $W/Generic.kl $S/usr/keylayout/Generic.kl 644; grep -q '^key 88 *VOLUME_UP' $S/usr/keylayout/Generic.kl; grep -q '^key 28 *ENTER' $S/usr/keylayout/Generic.kl
# Esc is Back everywhere, on every keyboard; the fallback of Android loses to apps that swallow Esc
for f in $S/usr/keylayout/*.kl; do sed -E 's/^(key 1 +)ESCAPE/\1BACK/' $f > $W/k.kl; cmp -s $W/k.kl $f || put $W/k.kl $f 644; done; grep -q '^key 1 *BACK' $S/usr/keylayout/Generic.kl
# Ctrl+Space changes the layout everywhere, also inside a text field
sed 's/fallback LANGUAGE_SWITCH/replace LANGUAGE_SWITCH/' $S/usr/keychars/Generic.kcm > $W/Generic.kcm; put $W/Generic.kcm $S/usr/keychars/Generic.kcm 644; grep -q 'replace LANGUAGE_SWITCH' $S/usr/keychars/Generic.kcm
# video: decoded frames go to the screen as they are; without this the CPU copies every frame, 7 a second on a J3355
sed 's/\(ffmpeg-codec2.hwaccel.drm\) 0/\1 1/' $S/etc/init.sh > $W/init.sh; [ $(grep -c 'hwaccel.drm 1' $W/init.sh) = 2 ]; put $W/init.sh $S/etc/init.sh $(stat -c %a $S/etc/init.sh)
# updates: the public key and the address of the server (keys/server, one line). Without them the box works, only updates are off
for f in ota.pub server; do [ ! -f $K/$f ] || put $K/$f $S/etc/tv/$f 644; done
put $I/tv.rc $S/etc/init/tv.rc 644
put $W/KotikTv.apk $S/system_ext/priv-app/KotikTv/KotikTv.apk 644
put $I/privapp-kotiktv.xml $S/system_ext/etc/permissions/privapp-dev.kotik.tv.xml 644
put $I/sysconfig-kotiktv.xml $S/system_ext/etc/sysconfig/hiddenapi-dev.kotik.tv.xml 644
# Google Chrome for Intel with Google's signature, taken from Google's own Android 16 emulator image; the store updates it
[ ! -f $W/gx36/Chrome.apk ] || for a in Chrome TrichromeLibrary; do put $W/gx36/$a.apk $S/product/app/$a/$a.apk 644; done
# Google services built for Intel, from Google's own Android 14 emulator image with the Play Store: the ARM ones hang in the translator.
# Only that image has them with Google's real signature; the ones from the TV emulator image are signed with a test key and
# Google's server refuses them the store (INVALID_SCOPE). The store itself stays the TV one from MindTheGapps (ARM, same signature),
# it updates itself to the Intel one. YouTube comes from the TV emulator image, its signature is real.
# GOOGLE=arm, or no gp folder, gives the image with the ARM services, nothing else to change
[ -n "${GOOGLE:-}" ] || { [ -d $W/gp/x ] && GOOGLE=x64 || GOOGLE=arm; }; export GOOGLE
if [ $GOOGLE = x64 ]; then X=$W/gp/x
  put $X/PrebuiltGmsCore.apk $S/product/priv-app/PrebuiltGmsCorePano/PrebuiltGmsCorePano.apk 644
  put $X/GoogleServicesFramework.apk $S/system_ext/priv-app/GoogleServicesFramework/GoogleServicesFramework.apk 644
  put $X/YouTubeLeanback.apk $S/product/app/YouTubeLeanback/YouTubeLeanback.apk 644
  # libraries of the same store version (39.4.25-23, build 600544517) from Google's Intel TV image, see image/abi.sh
  for l in $W/gp/tubesky-x86/*.so; do put $l $S/product/priv-app/Tubesky/lib/x86/$(basename $l) 644; done
  f=$S/product/etc/permissions/privapp-permissions-google-product.xml; python3 $I/gperm.py $f $X/privapp-permissions-google-p.xml $W/gp.xml com.google.android.gms com.android.vending; put $W/gp.xml $f 644
  f=$S/system_ext/etc/permissions/privapp-permissions-google-system_ext.xml; python3 $I/gperm.py $f $X/privapp-permissions-google-se.xml $W/gp.xml com.google.android.gsf; put $W/gp.xml $f 644
fi
[ ! -f $W/overlay/TvOverlay.apk ] || put $W/overlay/TvOverlay.apk $S/product/overlay/TvOverlay.apk 644
rm -rf $(dirname "$(find $S -name LineageSetupWizard.apk | head -1)")
python3 - $S/build.prop $S/product/etc/build.prop $S/system_ext/etc/build.prop <<'E'
import sys
import os
V=open(os.environ['TVBOX_WORK']+'/version').read().strip()
drop=('ro.product.cpu.abilist','ro.system_ext.build.fingerprint=','ro.product.locale=','persist.sys.timezone=','lineage.updater.uri=','atv.setup.bt_remote_pairing=')
for f in sys.argv[1:]:
    s=[l for l in open(f).read().split('\n') if not l.startswith(drop)]
    if f.endswith('system/build.prop'):
        s+=['','# TV box','ro.product.locale='+os.environ.get('TVBOX_LOCALE','en-US'),'ro.product.cpu.abilist=x86_64,x86,arm64-v8a,armeabi-v7a,armeabi',
            'ro.product.cpu.abilist32=x86,armeabi-v7a,armeabi','ro.product.cpu.abilist64=x86_64,arm64-v8a',  # the store picks Intel builds first
            'ro.tv.google='+os.environ['GOOGLE'],'persist.sys.timezone='+os.environ.get('TVBOX_TZ','Etc/UTC'),'atv.setup.bt_remote_pairing=false','ro.tv.build='+V,'ro.config.media_vol_default=12','persist.sys.fflag.override.settings_new_keyboard_ui=false','']
    # a new value for every build: Android then looks at every app afresh (processor, permissions) after an update and after a rollback
    if '/system_ext/' in f: s+=['ro.system_ext.build.fingerprint=Kotik/tv/tv:14/'+V+':userdebug/dev-keys','']
    open(f,'w').write('\n'.join(s))
E
for n in Vendor_1283_Product_0000 Vendor_1283_Product_0001 ITE8708_CIR_transceiver ITE8713_CIR_transceiver rc-core_loopback_device; do put $P/keylayout/remote.kl $S/usr/keylayout/$n.kl 644; done

python3 - $S/vendor/etc <<'E'
# video up to 1080p, no AV1; one sound path: the "speaker", which audio.sh points at HDMI or 3.5 mm
import re,sys
d=sys.argv[1]
for f in ('media_codecs_ffmpeg_c2.xml','media_codecs_google_c2_video.xml','media_codecs_google_c2.xml'):
    s=open(d+'/'+f).read()
    s=re.sub(r'\n *<MediaCodec [^>]*video/av01.*?</MediaCodec>','',s,flags=re.S)
    s=re.sub(r'max="(2048x2048|4096x4096|4080x4080|3840x3840|4096x2304)"','max="1920x1920"',s)
    s=re.sub(r'(type="video/hevc">.*?<Limit name="size"[^>]*max=)"1920x1920"',r'\1"4096x4096"',s,flags=re.S) if 'ffmpeg' in f else s   # the 4K wallpaper
    open(d+'/'+f,'w').write(s)
f=d+'/audio_policy_configuration.xml'; s=open(f).read()
n=s.replace('<xi:include href="hdmi_audio_policy_configuration.xml"/>','')
assert n!=s; open(f,'w').write(n)
E
