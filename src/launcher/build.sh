#!/bin/bash
# Builds KotikTv.apk. Usage: build.sh OUT_DIR. Needs android-all jar (system API classes) next to the work files.
set -eu
out=$(realpath "$1"); . "$(dirname "$0")/../env.sh"; cd "$SRC/launcher"; B=$BT; P=$AJ; A=$W/android-all.jar
rm -rf "$out"/app; mkdir -p "$out"/app/cls
$B/aapt2 compile --dir res -o "$out"/app/res.zip
$B/aapt2 link -I $P --manifest AndroidManifest.xml --version-code "$(date +%s)" --version-name "$(date +%Y%m%d)" -o "$out"/app/base.apk "$out"/app/res.zip
javac -nowarn -source 17 -target 17 -d "$out"/app/cls -cp $A $(find src -name '*.java') 2>&1 | grep -E 'error|^[0-9]+ error' -A3 && exit 1 || true
$B/d8 --min-api 34 --lib $P --output "$out"/app $(find "$out"/app/cls -name '*.class') 2>&1 | grep -v '^Warning' || true
(cd "$out"/app && python3 -c "import zipfile;zipfile.ZipFile('base.apk','a',zipfile.ZIP_DEFLATED).write('classes.dex')")
$B/zipalign -f 4 "$out"/app/base.apk "$out"/app/aligned.apk
$B/apksigner sign --ks "$K/app.jks" --ks-pass file:"$K/app.pass" --out "$out"/KotikTv.apk "$out"/app/aligned.apk
ls -l "$out"/KotikTv.apk
