#!/bin/bash
# soak.sh NAME: 10 minutes of measuring the running VM with real use: Google Play and YouTube in turn, scrolling at home. Not root.
. "$(dirname "$0")/../env.sh"; cd "$W"; A="adb -s 127.0.0.1:5599"; $A shell 'getprop ro.tv.build' </dev/null
bash $SRC/test/rec.sh $1 10 & sleep 20
for n in 1 2 3; do $A shell 'monkey -p com.android.vending -c android.intent.category.LEANBACK_LAUNCHER 1; sleep 25; input keyevent 3; sleep 5; monkey -p com.google.android.youtube.tv -c android.intent.category.LEANBACK_LAUNCHER 1; sleep 25; input keyevent 3; sleep 5; dumpsys gfxinfo dev.kotik.tv reset >/dev/null; for k in 20 20 22 22 21 21 20 22 22 19 19 19 20 20 20; do input keyevent $k; sleep 0.35; done; dumpsys gfxinfo dev.kotik.tv | grep -E "Total frames|Janky|Missed Vsync"' </dev/null 2>/dev/null | grep -E 'frames|Missed'; sleep 60; done
wait; $A shell 'cat /data/tv/watch.log; uptime' </dev/null; grep -E 'cpu' rec-$1.log | sed -E 's/.* ([0-9]+)%idle.*/\1/' | sort -n | awk '{a[NR]=$1} END{print "idle of 400: min",a[1],"median",a[int((NR+1)/2)],"max",a[NR],"samples",NR}'; echo SOAK-END
