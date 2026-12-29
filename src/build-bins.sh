#!/bin/bash
# build-bins.sh: everything that is compiled goes to the work folder: the launcher, the overlay, the services, the installer. Not root.
set -eu
. "$(dirname "$0")/env.sh"; mkdir -p "$W/overlay"
bash "$SRC/launcher/build.sh" "$W"
bash "$SRC/image/overlay/build.sh" "$W/overlay/TvOverlay.apk"
CC=$(ls -d "$SDK"/ndk/28*/toolchains/llvm/prebuilt/linux-x86_64/bin | tail -1)/x86_64-linux-android34-clang
for n in irmapd tvkeys tvwatch tvstat; do "$CC" -O2 -s -static -Wall -Wextra -Werror "$SRC/$n/$n.c" -o "$W/$n"; done
"$CC" -O2 -s -static "$SRC/image/irsend.c" -o "$W/irsend"   # only for tests: sends codes of a remote through rc-loopback
go() { (cd "$1" && CGO_ENABLED=0 command go build -trimpath -ldflags='-s -w' -o "$2" .); }
go "$SRC/tvdial" "$W/tvdial"; go "$SRC/install/setup" "$W/setup.bin"; go "$SRC/test/ssdp" "$W/ssdp"
python3 "$SRC/tools/waitbar.py" "$W"
echo BINS-OK
