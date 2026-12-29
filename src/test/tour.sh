# tour.sh: runs in the demo VM and walks through the box; keys only
k() { input keyevent $1; sleep ${2:-0.7}; }
am start -n dev.kotik.tv/.Home >/dev/null 2>&1; sleep 30
k 20; k 22; k 22 1; k 20 1; k 22 0.5; k 22 0.5; k 22 1.2; k 21 0.4; k 21 0.4; k 21; k 19; k 19 1; k 19 1.5
k 82 2; k 20; k 20; k 20; k 20; k 20; k 20 1; k 19 0.5; k 19 0.5; k 19 0.5; k 4 1.5
am start -n dev.kotik.tv/.Remote >/dev/null; sleep 4
for c in 4001 4002 4003 4004; do /data/irsend $c 3 110 >/dev/null 2>&1; sleep 1.8; done; sleep 1
k 3 2
am start -n dev.kotik.tv/.Update >/dev/null; sleep 1; echo check > /data/data/dev.kotik.tv/files/cmd; sleep 7
k 3 1.5
am start -a android.settings.SETTINGS >/dev/null; sleep 3; k 20 1; k 20 1; k 20 1; k 20 1; k 20 1.5; k 3 1.5
monkey -p com.android.vending -c android.intent.category.LEANBACK_LAUNCHER 1 >/dev/null 2>&1; sleep 6; k 3 1.5
monkey -p com.google.android.youtube.tv -c android.intent.category.LEANBACK_LAUNCHER 1 >/dev/null 2>&1; sleep 14; k 3 4
echo TOUR-END
