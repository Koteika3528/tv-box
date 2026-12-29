#!/bin/bash
# vm.sh DISK [qemu args]: CPU like Celeron J3455, 4 GB RAM, HD audio. ADB on 127.0.0.1:5599, monitor and serial in run in the work folder. Run with sudo.
. "$(dirname "$0")/../env.sh"; D=$1; shift; N=$W/run$VM; P=$((5599 + ${VM:-0})); mkdir -p $N   # VM=2: a second machine beside the first
[ -f $W/vars$VM.fd ] || cp /usr/share/OVMF/OVMF_VARS_4M.fd $W/vars$VM.fd
if [ "$GL" = 0 ]; then V="-device virtio-vga,xres=${VMX:-1920},yres=${VMY:-1080} -display none"; else V="-device virtio-vga-gl,xres=${VMX:-1920},yres=${VMY:-1080} -display egl-headless,rendernode=/dev/dri/renderD128"; fi
exec nice qemu-system-x86_64 -name tvbox -machine q35 -accel kvm -cpu Denverton-v3 -smp 4 -m 4096 \
 -drive if=pflash,format=raw,readonly=on,file=/usr/share/OVMF/OVMF_CODE_4M.fd -drive if=pflash,format=raw,file=$W/vars$VM.fd \
 -device ahci,id=a -drive id=d,if=none,format=raw,file=$D,cache=unsafe,discard=unmap -device ide-hd,drive=d,bus=a.0 \
 $V -device qemu-xhci -device usb-kbd -device usb-tablet -audiodev none,id=s -device ich9-intel-hda -device hda-output,audiodev=s \
 -netdev user,id=n${NET:+,net=$NET},hostfwd=tcp:127.0.0.1:$P-:5555,hostfwd=tcp:127.0.0.1:$((P + 1000))-:22 -device e1000e,netdev=n \
 -chardev socket,id=c,path=$N/ser,server=on,wait=off,logfile=$N/serial.log -serial chardev:c -monitor unix:$N/mon,server,nowait -pidfile $N/pid "$@"
