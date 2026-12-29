#!/system/bin/sh
# A freshly updated slot that hangs before Android is up gets a restart, so GRUB can count it and go back.
sleep 300
[ "$(getprop sys.boot_completed)" = 1 ] && exec sleep 2147483
. /system/etc/tv/lib.sh
mkdir -p /data/tv; esp_on; t=$(env_get tries); off
[ "$t" = ok ] || setprop sys.powerctl reboot
exec sleep 2147483
