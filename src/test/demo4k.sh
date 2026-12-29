#!/bin/bash
# after demo.sh: brings the demo VM to 3840x2160 with the current launcher and a test IR receiver
. "$(dirname "$0")/../env.sh"; cd "$W"; A="adb -s 127.0.0.1:5599"
S() { bash $SRC/image/ser.sh "$1" ${2:-1} >/dev/null; }
for i in $(seq 30); do bash $SRC/image/ser.sh 'getprop sys.boot_completed' 1 | grep -qx 1 && break; done; sleep 6
S 'modprobe rc-loopback; setprop service.adb.root 1; stop adbd; start adbd' 2; adb connect 127.0.0.1:5599; sleep 1
$A install --no-incremental -r KotikTv.apk; $A push irsend /data/irsend; $A push $SRC/test/tour.sh /data/tour.sh; $A shell chmod 755 /data/irsend
$A shell wm density 640; $A shell 'ls -la /dev/vport* /dev/virtio-ports'
S 'setprop debug.drm.mode.force 3840x2160@60; stop; sleep 2; start' 5
for i in $(seq 30); do bash $SRC/image/ser.sh 'getprop sys.boot_completed' 1 | grep -qx 1 && break; done; sleep 5
S 'start adbd' 1; adb connect 127.0.0.1:5599; $A shell 'wm size; id' ; echo DEMO-READY
