#!/bin/bash
# Standalone GRUB for the installed system: grub-efi.sh OUT.efi
set -eu
t=$(mktemp); cat > $t <<'E'
search --no-floppy --set=esp --label TVBOOT
configfile ($esp)/EFI/tv/grub.cfg
E
grub-mkstandalone -O x86_64-efi -o "$1" --locales= --fonts= --themes= --modules="part_gpt fat ext2 search search_label loadenv configfile normal linux all_video efi_gop test echo reboot" "boot/grub/grub.cfg=$t" 2>&1 | tail -1
rm -f $t
