#!/system/bin/sh
# Runs once Android is up: first start settings, then marks this slot as good.
. /system/etc/tv/lib.sh
if [ ! -e /data/tv/first ]; then
  settings put global device_provisioned 1
  settings put secure user_setup_complete 1
  settings put secure tv_user_setup_complete 1
  cmd package set-home-activity dev.kotik.tv/.Home
  am start -n dev.kotik.tv/.Home
  for a in /system/etc/tv/apk/*.apk; do [ -e "$a" ] && pm install -r -i com.android.vending "$a" >/dev/null 2>&1; done
  touch /data/tv/first
fi
# the pointer for Chrome (Mouse.java)
m=dev.kotik.tv/dev.kotik.tv.Mouse; a=$(settings get secure enabled_accessibility_services)
case "$a" in *"$m"*) ;; null|"") settings put secure enabled_accessibility_services $m;; *) settings put secure enabled_accessibility_services "$a:$m";; esac
settings put secure accessibility_enabled 1
appops set dev.kotik.tv SYSTEM_ALERT_WINDOW allow
sleep 20   # a slot counts as good only if the system stays up
[ "$(getprop init.svc.surfaceflinger)" = running ] && pidof system_server >/dev/null || exit 0
esp_on || exit 0
cur=$(getprop ro.boot.slot_suffix); want=$(env_get slot); t=$(env_get tries)
if [ "$(env_get back)" = 1 ]; then env_put $cur ok; echo fail > /data/tv/result
elif [ "$cur" = "$want" ] && [ "$t" != ok ]; then env_put $cur ok; echo ok > /data/tv/result; fi
off
