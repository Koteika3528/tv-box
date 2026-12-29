#!/bin/bash
# static overlay: remote buttons that work in every app. build.sh OUT.apk
set -eu
. "$(dirname "$0")/../../env.sh"; cd "$SRC/image/overlay"; B=$BT; P=$AJ; t=$(mktemp -d); mkdir -p "$(dirname "$1")"
$B/aapt2 compile --dir res -o $t/r.zip
$B/aapt2 link -I $P --manifest AndroidManifest.xml --min-sdk-version 34 --target-sdk-version 34 --version-code 1 --version-name 1 -o $t/o.apk $t/r.zip
$B/zipalign -f 4 $t/o.apk $t/a.apk
$B/apksigner sign --ks "$K/app.jks" --ks-pass file:"$K/app.pass" --out "$1" $t/a.apk 2>/dev/null
rm -rf $t; ls -l "$1"
