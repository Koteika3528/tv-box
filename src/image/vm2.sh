#!/bin/bash
# vm2.sh: install test. ssd.img = empty 128 GB disk, STICK (default tv.iso) = USB stick
. "$(dirname "$0")/../env.sh"; exec bash $SRC/image/vm.sh $W/ssd.img -drive id=u,if=none,format=raw,file=${STICK:-$W/tv.iso},readonly=${RO:-on} -device usb-storage,drive=u,bootindex=1,removable=on
