#!/system/bin/sh
# Applies an unpacked update to the slot that is not running. Nothing the running system uses is changed.
# list lines: F uid gid mode label sha path | M dir | L symlink target | D delete ; K sha kernel|initrd
. /system/etc/tv/lib.sh
cd /data/tv/up || exit 1; X=/data/tv/up/x; M=/data/tv/new
cur=$(getprop ro.boot.slot_suffix); [ "$cur" = _a ] && nx=_b || nx=_a
pr() { echo $1 > progress; }
die() { echo "FAIL $*"; umount $M 2>/dev/null; [ -z "$LO" ] || losetup -d $LO; off; exit 1; }
pr 0
[ "$(getprop ro.tv.build)" = "$(cat $X/base)" ] || die base
for h in $X/f/*; do [ -e "$h" ] || continue; [ "$(sha256sum "$h" | cut -c1-64)" = "${h##*/}" ] || die "blob $h"; done
pr 5; esp_on || die esp; sys_on || die sys
[ "$(env_get slot)" = "$cur" ] && [ "$(env_get tries)" = ok ] || die "slot not settled"
kb() { echo $(($(stat -c %b "$1" 2>/dev/null || echo 0) / 2)); }   # sizes in KB: the shell counts in 32 bits
sz=$(du -k $SYS/system$cur.img | cut -f1)
rm -f $SYS/system$nx.img
fr=$(df -k $SYS | tail -1 | awk '{print $4}'); [ $((sz + 200000)) -lt $fr ] || die space
cp $SYS/system$cur.img $SYS/system$nx.img & j=$!   # not dd: toybox dd silently writes zeros past 1.8 GB
while kill -0 $j 2>/dev/null; do pr $((5 + $(kb $SYS/system$nx.img) / 1024 * 50 / (sz / 1024))); sleep 1; done
wait $j || die copy
sync; pr 60
cmp $SYS/system$cur.img $SYS/system$nx.img || die "copy differs"
pr 78
cp $SYS/kernel$cur $SYS/kernel$nx && cp $SYS/initrd$cur.img $SYS/initrd$nx.img || die kernel
mkdir -p $M; LO=$(losetup -f -s $SYS/system$nx.img) && mount -t ext4 -o rw $LO $M || die mount
while read -r k u g m l h f; do
  t="$M/$f"
  case $k in
    M) [ -d "$t" ] || mkdir "$t"; chown $u:$g "$t"; chmod $m "$t"; setfattr -n security.selinux -v $l "$t";;
    F) rm -f "$t"; cat "$X/f/$h" > "$t" || die "write $f"; chown $u:$g "$t"; chmod $m "$t"; setfattr -n security.selinux -v $l "$t";;
    L) rm -f "$t"; ln -s "$h" "$t"; chown -h $u:$g "$t";;
    D) rm -f "$t";;
    K) [ "$f" = kernel ] && o=$SYS/kernel$nx || o=$SYS/initrd$nx.img; cat "$X/f/$h" > $o || die kernel;;
  esac || die "$k $f"
done < $X/list
sync; umount $M || die umount; losetup -d $LO; pr 85
LO=$(losetup -f -s -r $SYS/system$nx.img) && mount -t ext4 -o ro $LO $M || die remount
while read -r k u g m l h f; do case $k in
  F) [ "$(sha256sum "$M/$f" | cut -c1-64)" = $h ] || die "check $f";;
  K) [ "$f" = kernel ] && o=$SYS/kernel$nx || o=$SYS/initrd$nx.img; [ "$(sha256sum $o | cut -c1-64)" = $h ] || die "check $f";;
esac; done < $X/list
umount $M; losetup -d $LO; pr 95; rm -rf /data/system/package_cache/*
env_put $nx 3; [ "$(env_get slot)" = $nx ] || die env
off; pr 100; echo OK
