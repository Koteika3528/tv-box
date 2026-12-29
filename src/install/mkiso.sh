#!/bin/bash
# USB image: mkiso.sh OUT.iso. Root. Needs sys.img, setup.bin, grubx64.efi in the work folder. EXTRA="kernel args" for test builds.
set -eu
. "$(dirname "$0")/../env.sh"; P=$SRC/install; O=$(realpath -m "$1"); T=$W/isotree; R=$W/ramfs; I=$W/x21/inst; L=TVSETUP
V=$W/stock; mkdir -p $V; mountpoint -q $V || mount -o ro,loop $W/x21/system.img $V; trap "umount $V" EXIT   # its drivers go to the installer
rm -rf $T $R; mkdir -p $T/tv $T/EFI/BOOT $T/boot/grub $R
# --- small system the installer runs in
mkdir -p $R/{bin,sbin,proc,sys,dev,run,tmp,src,simg,esp,dst,lib/modules,etc,usr}
cp $W/x21/ird/bin/busybox $R/bin/; ln -s busybox $R/bin/sh; cp $W/setup.bin $R/bin/setup; ln -s ../bin $R/usr/bin; ln -s ../sbin $R/usr/sbin; ln -s ../lib $R/usr/lib; ln -s lib $R/lib64
need() { chroot $I /usr/bin/ldd "$1" 2>/dev/null | grep -o '/[^ ]*' ; }
for t in sfdisk mkfs.vfat mkfs.ext4 wipefs efibootmgr; do
  p=$(for d in usr/sbin usr/bin; do [ -e $I/$d/$t ] && echo /$d/$t; done | head -1); cp -L $I$p $R/bin/$t
  need $p | while read -r l; do cp -L --update=none "$I$l" $R/lib/ 2>/dev/null || true; done
done
for l in $(ldd $R/bin/busybox | grep -o '/[^ ]*'); do cp -L --update=none $l $R/lib/ || true; done
cp $I/etc/mke2fs.conf $R/etc/ 2>/dev/null || true
# drivers that are not inside the kernel
M=$(ls -d $V/system/lib/modules/6*); K=$(basename $M); mkdir -p $R/lib/modules/$K
for m in ahci nvme xhci-pci usbhid hid-generic usb-storage uas sd_mod vfat nls_cp437 nls_iso8859-1 nls_utf8 nls_ascii ext4 isofs erofs loop simpledrm evdev sdhci-pci sdhci-acpi mmc_block efivarfs hid-logitech-dj hid-apple; do
  modprobe -d $V/system -S $K --show-depends $m 2>/dev/null | awk '$1=="insmod"{print $2}' | while read -r f; do
    r=${f#*/lib/modules/$K/}; mkdir -p $R/lib/modules/$K/$(dirname $r); cp --update=none $M/$r $R/lib/modules/$K/$r; echo "/lib/modules/$K/$r" >> $R/etc/mods; done
done
[ ! -f $R/etc/mods ] || awk '!s[$0]++' $R/etc/mods > $R/etc/m && mv $R/etc/m $R/etc/mods || true
cat > $R/init <<'E'
#!/bin/busybox sh
/bin/busybox --install -s /bin 2>/dev/null
export PATH=/bin:/sbin
mount -t proc proc /proc; mount -t sysfs sys /sys; mount -t devtmpfs dev /dev; mount -t tmpfs run /run
for m in $(cat /etc/mods 2>/dev/null); do insmod $m 2>/dev/null; done
mount -t efivarfs efivarfs /sys/firmware/efi/efivars 2>/dev/null
i=0
while [ $i -lt 40 ]; do
  for d in $(blkid | grep 'LABEL="TVSETUP"' | cut -d: -f1); do
    for t in vfat iso9660; do mount -t $t -o ro $d /src 2>/dev/null && break; done
    [ -f /src/system.efs ] && break 2; umount /src 2>/dev/null
  done
  i=$((i+1)); sleep 1
done
if [ -f /src/system.efs ]; then
  b=$(basename $d); p=$(readlink -f /sys/class/block/$b); [ -f $p/partition ] && b=$(basename $(dirname $p)); echo $b > /run/srcdev
  mount -t erofs -o ro,loop /src/system.efs /simg || echo "The system file on the stick cannot be read, write the stick again" > /run/error
else echo "The installation stick is not visible. Remove it, use another port and try again" > /run/error; fi
/bin/setup
echo; echo "Setup stopped. Shell:"; exec sh
E
chmod 755 $R/init
( cd $R; find . | cpio -o -H newc 2>/dev/null | gzip -6 ) > $T/setup.img
# --- files of the stick
cp $W/iso21/kernel $T/tv/kernel; cp $W/initrd.img $T/tv/initrd.img; cp $W/iso21/ramdisk-recovery.img $T/tv/recovery.img
cp $W/grubx64.efi $T/tv/grubx64.efi; cp $P/grub.cfg $T/tv/grub.cfg
[ -z "${EXTRA:-}" ] || echo "set args=\"\$args $EXTRA\"" > $T/tv/extra.cfg
if [ ! -f $W/system.efs ] || [ $W/sys.img -nt $W/system.efs ]; then
  mkdir -p $W/efs; ln -f $W/sys.img $W/efs/system.img; mkfs.erofs -zlz4hc,9 -C65536 --quiet $W/system.efs $W/efs; (cd $W/efs; sha256sum system.img) > $W/system.sha256
fi
ln -f $W/system.efs $T/system.efs; cp $W/system.sha256 $T/
[ $(stat -c %s $T/system.efs) -lt 4294967295 ] || { echo "system.efs does not fit FAT32"; exit 1; }
cat > $T/boot/grub/grub.cfg <<E
set timeout=0
set gfxpayload=keep
insmod all_video
search --no-floppy --set=root --label $L
linux /tv/kernel quiet loglevel=3 panic=20 usbcore.autosuspend=-1 vt.global_cursor_default=0 ${SETUPARGS:-}
initrd /setup.img
boot
E
t=$(mktemp); echo "search --no-floppy --set=root --label $L
configfile (\$root)/boot/grub/grub.cfg" > $t
grub-mkstandalone -O x86_64-efi -o $T/EFI/BOOT/BOOTX64.EFI --locales= --fonts= --themes= --modules="part_gpt part_msdos fat iso9660 search search_label configfile normal linux all_video efi_gop test echo" "boot/grub/grub.cfg=$t" 2>/dev/null; rm -f $t
# --- El Torito + GPT, so both Rufus modes work
E=$W/efi-boot.img; rm -f $E; truncate -s 16M $E; mkfs.vfat -n TVEFI $E >/dev/null; mmd -i $E ::/EFI ::/EFI/BOOT; mcopy -i $E $T/EFI/BOOT/BOOTX64.EFI ::/EFI/BOOT/
xorriso -as mkisofs -quiet -iso-level 3 -r -J -joliet-long -V $L -o $O -append_partition 2 0xef $E -appended_part_as_gpt -e --interval:appended_partition_2:all:: -no-emul-boot $T 2>&1 | grep -v '^$' || true
ls -l $O; sha256sum $O | cut -c1-64 > $O.sha256
