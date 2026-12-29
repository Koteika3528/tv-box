#!/bin/bash
# dummy.sh N: installs a test package with N TV entries into the VM
. "$(dirname "$0")/../env.sh"; cd "$W"; mkdir -p dummy; B=$BT; P=$AJ
python3 - $1 > dummy/AndroidManifest.xml <<'E'
import sys
print('<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="dev.kotik.dummy"><uses-sdk android:minSdkVersion="34" android:targetSdkVersion="34"/><application android:hasCode="false" android:label="Проба"><activity android:name="android.app.Activity" android:exported="true"/>')
for i in range(int(sys.argv[1])): print(f'<activity-alias android:name=".A{i}" android:targetActivity="android.app.Activity" android:exported="true" android:label="Проба {i+1}"><intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LEANBACK_LAUNCHER"/></intent-filter></activity-alias>')
print('</application></manifest>')
E
$B/aapt2 link -I $P --manifest dummy/AndroidManifest.xml -o dummy/o.apk && $B/zipalign -f 4 dummy/o.apk dummy/a.apk && $B/apksigner sign --ks "$K/app.jks" --ks-pass file:"$K/app.pass" --out dummy/d.apk dummy/a.apk 2>/dev/null
adb -s 127.0.0.1:5599 install -r dummy/d.apk
