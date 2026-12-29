#!/bin/bash
# demo.sh BASE_DISK: VM for screenshots and video, 3840x2160, more cores than the real box. BASE_DISK stays unchanged (overlay)
. "$(dirname "$0")/../env.sh"; D=$(realpath "$1"); cd "$W"; mkdir -p run; rm -f demo.qcow2; qemu-img create -q -f qcow2 -b "$D" -F raw demo.qcow2; cp /usr/share/OVMF/OVMF_VARS_4M.fd demo-vars.fd
exec qemu-system-x86_64 -name tvdemo -machine q35 -accel kvm -cpu host -smp 8 -m 6144 \
 -drive if=pflash,format=raw,readonly=on,file=/usr/share/OVMF/OVMF_CODE_4M.fd -drive if=pflash,format=raw,file=demo-vars.fd \
 -device ahci,id=a -drive id=d,if=none,format=qcow2,file=demo.qcow2,cache=unsafe -device ide-hd,drive=d,bus=a.0 \
 -device virtio-vga-gl,xres=3840,yres=2160 -display egl-headless,rendernode=/dev/dri/renderD128 \
 -device virtio-serial-pci -chardev socket,id=v,path=$W/run/raw,server=on,wait=off -device virtserialport,chardev=v,name=raw -device qemu-xhci -device usb-kbd -audiodev none,id=s -device ich9-intel-hda -device hda-output,audiodev=s \
 -netdev user,id=n,hostfwd=tcp:127.0.0.1:5599-:5555 -device e1000e,netdev=n \
 -chardev socket,id=c,path=$W/run/ser,server=on,wait=off,logfile=$W/run/serial.log -serial chardev:c -monitor unix:$W/run/mon,server,nowait -pidfile $W/run/pid
