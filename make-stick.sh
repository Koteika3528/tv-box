#!/bin/bash
# make-stick.sh LINEAGE.iso GAPPS.zip [VERSION]: one command from two downloads to tv-box.iso, the installer for a USB stick.
# With the release archive nothing has to be compiled. From a plain copy of the repository the programs are built first (needs JDK, Go, Android SDK).
# Одна команда: из двух скачанных файлов делает tv-box.iso, установщик на флешку.
set -eu
cd "$(dirname "$0")"; here=$PWD
[ $# -ge 2 ] || { echo "usage: ./make-stick.sh LINEAGE.iso GAPPS.zip [VERSION]"; exit 1; }
[ "$(id -u)" != 0 ] || { echo "run it as an ordinary user, it asks for sudo itself"; exit 1; }
iso=$(realpath "$1"); gapps=$(realpath "$2"); ver=${3:-$(date +%Y%m%d).1}
. src/env.sh; mkdir -p "$W" "$K"; chmod 700 "$K"
miss=; for t in 7z unzip unsquashfs mksquashfs fsck.erofs mkfs.erofs cpio curl xorriso mformat mkfs.vfat grub-mkimage setfattr ffmpeg python3 openssl; do command -v $t >/dev/null || miss="$miss $t"; done
[ -z "$miss" ] || { echo "not installed:$miss"; echo "sudo apt install p7zip-full unzip squashfs-tools erofs-utils cpio curl xorriso mtools dosfstools grub-efi-amd64-bin grub-common attr python3-pil ffmpeg"; exit 1; }
[ "$(df -BG --output=avail "$W" | tail -1 | tr -dc 0-9)" -ge 30 ] || { echo "30 GB of free space are needed in $W"; exit 1; }
if [ -d prebuilt ]; then
    cp -rn prebuilt/. "$W/"; export TVBOX_PREBUILT=1
    [ -f "$K/ota.pem" ] || (umask 077; openssl ecparam -name prime256v1 -genkey -noout -out "$K/ota.pem")
    openssl pkey -in "$K/ota.pem" -pubout -outform DER -out "$K/ota.pub"
else
    src/tools/keys.sh
fi
echo "1/3 unpacking"; bash src/tools/prepare.sh "$iso" "$gapps"
[ -d prebuilt ] || { echo "2/3 programs"; bash src/build-bins.sh; }
echo "3/3 system image and ISO, about ten minutes, sudo is needed here"
sudo TVBOX_WORK="$W" TVBOX_KEYS="$K" TVBOX_LOCALE="$TVBOX_LOCALE" TVBOX_TZ="$TVBOX_TZ" bash src/image/all.sh "$ver" "$here/tv-box.iso"
sudo chown "$(id -u):$(id -g)" "$here/tv-box.iso"; ls -lh "$here/tv-box.iso"
echo "Write tv-box.iso to a USB stick (Rufus, GPT, UEFI). Do not publish it: apps of Google are inside."
