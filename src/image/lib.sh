# shared by boot.sh and update.sh
ESP=/data/tv/esp; SYS=/data/tv/sys
dev() { blkid 2>/dev/null | grep "LABEL=\"$1\"" | head -1 | cut -d: -f1; }
esp_on() { mkdir -p $ESP; mountpoint -q $ESP || mount -t vfat -o rw,umask=077 "$(dev TVBOOT)" $ESP; }
sys_on() { mkdir -p $SYS; mountpoint -q $SYS || mount -t ext4 -o rw,noatime "$(dev TVSYS)" $SYS; }
off() { sync; umount $ESP 2>/dev/null; umount $SYS 2>/dev/null; }
env_get() { grep "^$1=" $ESP/EFI/tv/grubenv | cut -d= -f2; }
env_put() { # slot tries: whole 1024 byte GRUB block at once
  printf '# GRUB Environment Block\nslot=%s\ntries=%s\n' "$1" "$2" > /data/tv/ge
  n=$(stat -c %s /data/tv/ge); head -c $((1024 - n)) /dev/zero | tr '\0' '#' >> /data/tv/ge
  [ "$(stat -c %s /data/tv/ge)" = 1024 ] && dd if=/data/tv/ge of=$ESP/EFI/tv/grubenv conv=notrunc 2>/dev/null; sync
}
