#!/system/bin/sh
# Google services for ARM and for Intel can't share their data (other builds, other versions). When an update or a rollback
# brings the other kind (ro.tv.google), their data and downloaded updates go before Android looks at the apps. The rest stays.
V=$(getprop ro.tv.google); L=$(cat /data/tv/google 2>/dev/null)
[ -n "$V" ] && [ "$V" != "$L" ] || exit 0
[ -f /data/system/packages.xml ] && for p in com.google.android.gms com.google.android.gsf com.android.vending; do
  rm -rf /data/data/$p /data/user_de/0/$p; for d in /data/app/*/$p-*; do [ ! -d "$d" ] || rm -rf "$d"; done
done
# an ARM YouTube from the store hides the Intel one in the system and is too slow here
[ "$V" = arm ] || for d in /data/app/*/com.google.android.youtube.tv-*; do [ ! -d "$d/lib/arm64" ] || rm -rf "$d" /data/data/com.google.android.youtube.tv; done
echo "$V" > /data/tv/google; sync
