#!/bin/bash
# all.sh VERSION OUT.iso ["kernel args for a test build"]: system image, initrd, boot loader, installer. Root, after build-bins.sh.
# VERSION is a date and a number, 20270101.1: updates compare it as numbers.
set -eu
. "$(dirname "$0")/../env.sh"
[[ $1 =~ ^[0-9]{8}\.[0-9]+$ ]] || { echo "version must look like 20270101.1"; exit 1; }
O=$(realpath -m "$2"); echo "$1" > "$W/version"
bash "$SRC/image/mkimg.sh"
bash "$SRC/image/mkinitrd.sh"
bash "$SRC/install/grub-efi.sh" "$W/grubx64.efi"
EXTRA="${3:-}" bash "$SRC/install/mkiso.sh" "$O"
echo ALL-OK
