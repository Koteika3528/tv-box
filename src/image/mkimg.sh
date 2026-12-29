#!/bin/bash
# Builds sys.img in the work folder from the stock LineageOS TV x86 system image + Google apps + our files.
# Run as root. Stock parts come from tools/prepare.sh: x21/system.img (system.efs of the ISO), gapps/z (MindTheGapps ATV).
set -eu
. "$(dirname "$0")/../env.sh"; P=$SRC; M=$W/mnt; S=$M/system
while mountpoint -q $M; do umount $M; done
cp --sparse=always $W/x21/system.img $W/sys.img
truncate -s 5900000000 $W/sys.img
e2fsck -fy $W/sys.img >/dev/null 2>&1 || true
resize2fs $W/sys.img >/dev/null 2>&1
mkdir -p $M; mount -o loop,rw $W/sys.img $M
con() { setfattr -n security.selinux -v "u:object_r:$1:s0" "$2"; }
ctx() { getfattr --only-values -n security.selinux "$1" 2>/dev/null | tr -d '\0'; }
put() { # put SRC DST MODE [context]: file into the image, label taken from the folder unless given
  local d; d=$(dirname "$2")
  if [ ! -d "$d" ]; then local up; up=$(dirname "$d"); [ -d "$up" ] || { mkdir -p "$up"; chmod 755 "$up"; setfattr -n security.selinux -v "$(ctx "$(dirname "$up")")" "$up"; }
    mkdir "$d"; chmod 755 "$d"; setfattr -n security.selinux -v "$(ctx "$up")" "$d"; fi
  cp "$1" "$2"; chown 0:0 "$2"; chmod "$3" "$2"
  if [ -n "${4:-}" ]; then con "$4" "$2"; else setfattr -n security.selinux -v "$(ctx "$d")" "$2"; fi
}
# things a TV does not need
for a in com.termux_118 com.googlecode.eyesfree.setorientation_1.1.4-10 net.sourceforge.opencamera xtmapper kernelsu Updater; do
  f=$(find $S -name "$a.apk" | head -1); [ -z "$f" ] || rm -rf "$(dirname "$f")"
done
# Google apps
( cd $W/gapps/z/system; find system product system_ext -type f | while read -r f; do
    case $f in */Katniss/*) continue;; esac   # voice search: no microphone here, and it hangs in the ARM translator
    case $f in system/*) t=$S/${f#system/};; *) t=$S/$f;; esac
    put "$f" "$t" 644
  done )
[ ! -f $P/mk.d/run.sh ] || . $P/mk.d/run.sh
for a in Katniss Updater kernelsu com.termux_118; do [ -z "$(find $S -name "$a.apk")" ] || { echo "LEFT IN IMAGE: $a"; exit 1; }; done
df -h $M | tail -1
umount $M
e2fsck -fy $W/sys.img >/dev/null 2>&1 || true
echo IMG-OK
