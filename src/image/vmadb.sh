#!/bin/bash
# switches on ADB inside the VM through the serial console and authorises this machine's key
. "$(dirname "$0")/../env.sh"; K=$(cat ~/.android/adbkey.pub)
A=127.0.0.1:$((5599 + ${VM:-0}))   # VM=2: the second machine, as in vm.sh
S() { bash $SRC/image/ser.sh "$1" 1 >/dev/null; }
S 'rm -f /data/misc/adb/k'
for ((i=0;i<${#K};i+=60)); do S "echo -n '${K:i:60}' >> /data/misc/adb/k"; done
S 'echo >> /data/misc/adb/k; cat /data/misc/adb/k > /data/misc/adb/adb_keys; chmod 640 /data/misc/adb/adb_keys; chown 1000:2000 /data/misc/adb/adb_keys; rm /data/misc/adb/k'
S 'settings put global development_settings_enabled 1; settings put global adb_enabled 1; setprop persist.adb.tcp.port 5555; stop adbd; start adbd'
adb disconnect $A >/dev/null; sleep 2; adb connect $A; sleep 1; adb devices
