# Disk layout and file copy, shared by the installer and by the test disk builder.
# tv_partition DISK ; tv_format ESP SYS DATA ; tv_copy SRC_DIR ESP_MNT SYS_MNT GRUB_EFI GRUB_CFG
tv_partition() {
  wipefs -af "$1" >/dev/null 2>&1
  sfdisk --wipe always --wipe-partitions always -q "$1" <<E
label: gpt
size=512MiB, type=U, name=TVBOOT
size=18GiB, type=L, name=TVSYS
type=L, name=TVDATA
E
}
tv_format() {
  mkfs.vfat -F 32 -n TVBOOT "$1" >/dev/null && mkfs.ext4 -qF -m 0 -L TVSYS "$2" && mkfs.ext4 -qF -m 1 -O ^metadata_csum_seed,^orphan_file -L TVDATA "$3"
}
tv_copy() { # progress lines go to stdout: "P percent"
  local s=$1 e=$2 r=$3 n=0 total
  mkdir -p $e/EFI/BOOT $e/EFI/tv $r/boot/grub
  cp $4 $e/EFI/BOOT/BOOTX64.EFI && cp $4 $e/EFI/tv/grubx64.efi && cp $5 $e/EFI/tv/grub.cfg || return 1
  printf '# GRUB Environment Block\nslot=_a\ntries=ok\n' > $e/EFI/tv/grubenv
  n=$(stat -c %s $e/EFI/tv/grubenv); head -c $((1024 - n)) /dev/zero | tr '\0' '#' >> $e/EFI/tv/grubenv
  cp $s/kernel $r/kernel_a && cp $s/initrd.img $r/initrd_a.img && cp $s/kernel $r/kernel_b && cp $s/initrd.img $r/initrd_b.img || return 1
  cp $s/ramdisk-recovery.img $r/recovery_a.img; cp $s/ramdisk-recovery.img $r/recovery_b.img
  dd if=/dev/zero of=$r/misc.img bs=1M count=4 2>/dev/null
  cat > $r/fstab.android <<'E'
$FS/system$SLOT.img system$SLOT
$FS/kernel$SLOT kernel$SLOT
$FS/initrd$SLOT.img initrd$SLOT
$FS/recovery$SLOT.img recovery$SLOT
$FS/misc.img misc
LABEL=TVDATA userdata ext4 noatime defaults
$FS/boot bootloader
none /sys/firmware/efi/efivars efivarfs defaults defaults
E
  printf 'SLOT=_a\nCMDLINE=\nMODE=normal\n' > $r/boot/grub/android.cfg
  total=$(stat -Lc %s $s/system.img); : > $r/system_a.img
  while [ $n -ge 0 ]; do
    [ $((SKIP * 67108864)) -lt $total ] || break
    dd if=$s/system.img of=$r/system_a.img bs=64M count=1 skip=$SKIP seek=$SKIP conv=notrunc 2>/dev/null || return 1
    SKIP=$((SKIP + 1)); echo "P $((SKIP * 67108864 * 100 / total))"
  done
  [ "$(stat -c %s $r/system_a.img)" = "$total" ] || return 1
  sync
}
SKIP=0
