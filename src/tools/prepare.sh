#!/bin/bash
# prepare.sh LINEAGE.iso GAPPS.zip: unpacks the stock parts into the work folder. Not root.
#   LINEAGE.iso  LineageOS TV x86 21.0 (Android 14), 64-bit with the ARM translator inside
#   GAPPS.zip    MindTheGapps 14.0.0 x86_64 ATV
# android-all.jar (classes of the Android system, only to compile the launcher) comes from Maven Central by itself.
# Optional, see README: gp (Google services for Intel), gx36 (Chrome for Intel), wp (your wallpaper).
set -eu
. "$(dirname "$0")/../env.sh"; mkdir -p "$W"; cd "$W"
for t in 7z unzip unsquashfs fsck.erofs cpio curl; do command -v $t >/dev/null || { echo "install $t first"; exit 1; }; done
[ -f iso21/system.efs ] || 7z x -y -oiso21 "$(realpath "$1")" >/dev/null
for f in system.efs initrd.img kernel ramdisk-recovery.img install.sfs; do [ -f iso21/$f ] || { echo "no $f in the ISO: another system or another version"; exit 1; }; done
mkdir -p x21
[ -f x21/system.img ] || { rm -rf x21/t; fsck.erofs --extract=x21/t iso21/system.efs >/dev/null; mv x21/t/system.img x21/; rm -rf x21/t; }
[ -d x21/ird ] || { mkdir x21/ird; (cd x21/ird; zcat ../../iso21/initrd.img | cpio -idm --quiet); }
[ -d x21/inst ] || unsquashfs -q -n -no-xattrs -d x21/inst iso21/install.sfs >/dev/null
mkdir -p gapps; [ -d gapps/z/system ] || unzip -q -o "$(realpath "$2")" -d gapps/z
J=14-robolectric-10818077
[ -n "${TVBOX_PREBUILT:-}" ] || [ -f android-all.jar ] || { curl -fL -o a.jar https://repo1.maven.org/maven2/org/robolectric/android-all/$J/android-all-$J.jar
  [ "$(sha1sum a.jar | cut -c1-40)" = "$(curl -fsL https://repo1.maven.org/maven2/org/robolectric/android-all/$J/android-all-$J.jar.sha1 | cut -c1-40)" ] && mv a.jar android-all.jar; }
[ -f wp/test-h264.mp4 ] || bash "$SRC/tools/testclips.sh"
du -sh x21 iso21 gapps; echo PREPARE-OK
