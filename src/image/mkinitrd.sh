#!/bin/bash
# initrd.img = stock one, but a system that cannot start reboots instead of waiting for a keyboard: GRUB then counts it and goes back
set -eu
. "$(dirname "$0")/../env.sh"; T=$W/ird2; rm -rf $T; mkdir $T; cd $T; zcat $W/iso21/initrd.img | cpio -idm 2>/dev/null
python3 - <<'E'
s=open('init').read(); a='debug_shell() { sh 2>&1; }'
assert a in s
s=s.replace(a,'debug_shell() {\n\tif [ "$1" = fatal-err ] && [ ! "$DEBUG" ]; then echo "This version does not start, restarting"; sleep 15; reboot -f; fi\n\tsh 2>&1\n}')
a='\nprocess_fstab\n'
assert s.count(a)==1   # an empty or broken system image: stock goes on and waits for the keyboard
s=s.replace(a,a+'[ "$RCVRY" ] || [ "$INSTALL" ] || [ -e /android/system/build.prop ] || debug_shell fatal-err\n')
open('init','w').write(s)
E
find . -exec touch -h -d @0 {} +; find . | LC_ALL=C sort | cpio -o -H newc --owner=0:0 --reproducible 2>/dev/null | gzip -9n > $W/initrd.img
ls -l $W/initrd.img
