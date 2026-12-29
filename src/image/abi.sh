#!/system/bin/sh
# Play Store for TV runs with Intel libraries. Google signs its TV store only with ARM libraries inside, and under the ARM
# translator it hangs: installs take minutes, the screen stops answering. The apk stays as Google signed it; the same libraries
# from Google's Intel build of the same version lie beside it (Tubesky/lib/x86, see mk.d/run.sh), and here Android is told to use them.
# Android looks inside the apk and writes "arm64" at the first start of every new version of the system, so this runs once then and
# starts the Android part again (about 15 s, the boot picture stays). A store updated by Google itself lives in /data and is not touched.
P=com.android.vending; F=/data/system/packages.xml; D=/system/product/priv-app/Tubesky; T=/data/tv/abi.xml; V=$(getprop ro.tv.build)
[ -d $D/lib/x86 ] || exit 0
say() { echo "$(date '+%F %T') $1" >> /data/tv/abi.log; }
line() { rm -f $T; abx2xml $F $T 2>/dev/null; [ -s $T ] || cp $F $T; L=$(tr '>' '\n' < $T | grep "<package name=\"$P\" codePath=\"$D\""); }
i=0; while [ ! -f $F ] || [ ! $F -nt /dev/.tvstart ]; do sleep 1; i=$((i+1)); [ $i -lt 300 ] || exit 0; done   # Android writes the list after it has looked at the apps
sleep 1; line
case $L in *'primaryCpuAbi="arm64-v8a"'*) ;; *) rm -f $T; exit 0 ;; esac
n=$(sed -n "s/^$V //p" /data/tv/abi.try 2>/dev/null); n=$((${n:-0}+1)); [ $n -le 3 ] || { rm -f $T; exit 0; }   # three tries for a version, then it stays as Android wants
echo "$V $n" > /data/tv/abi.try
setprop ctl.stop zygote; setprop ctl.stop zygote_secondary
i=0; while pidof system_server >/dev/null && [ $i -lt 30 ]; do sleep 0.5; i=$((i+1)); done
line; sed "/<package name=\"$P\" codePath=/s/primaryCpuAbi=\"arm64-v8a\"/primaryCpuAbi=\"x86\"/" $T > $T.n
if [ -s $T.n ] && grep -q "</packages>" $T.n; then
  cat $T.n > $F; rm -f /data/system/packages-backup.xml /data/system/packages.xml.reservecopy; say "store: Intel"
else say "store: not changed"; fi
rm -f $T $T.n; sync
setprop ctl.start zygote_secondary; setprop ctl.start zygote
