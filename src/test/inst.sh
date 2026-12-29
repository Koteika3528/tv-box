#!/bin/bash
# VM=2 inst.sh DISK ISO: installs the ISO on an empty 60 GB test disk with key presses. Root.
. "$(dirname "$0")/../env.sh"; I=$SRC/image; export VM; D=$(realpath -m "$1"); O=$(realpath "$2"); rm -f "$D" "$W/vars$VM.fd"; truncate -s 60G "$D"
systemd-run --unit=tvinst$VM --collect -E VM=$VM -E GL=0 -E TVBOX_WORK="$W" bash $I/vm.sh "$D" -drive id=u,if=none,format=raw,file="$O",readonly=on -device usb-storage,drive=u,bootindex=1,removable=on >/dev/null 2>&1
k() { bash $I/mon.sh "sendkey $1"; sleep 2; }
sleep 28; k ret; k ret; k right; k ret; for i in $(seq 60); do sleep 5; [ $(du -m "$D" | cut -f1) = "$P" ] && Z=$((Z+1)) || Z=0; P=$(du -m "$D" | cut -f1); [ $Z -ge 9 ] && [ $P -gt 2500 ] && break; done
bash $I/mon.sh shot inst$VM >/dev/null; bash $I/vmstop.sh; echo "INST-END $1 $P MB"
