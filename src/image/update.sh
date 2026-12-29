#!/system/bin/sh
# The root service of the launcher: updates, name, power, picture size. The launcher writes files/cmd, this service answers in files/state.
# Updates come from any web server (ota/release.py makes the folder for it). The address is one line in /system/etc/tv/server (from keys/server
# at the build) or in /data/tv/server; without an address or a public key updates are off. The server gets plain requests for files, nothing else.
# Only packages signed with ota.pem are accepted. A new version is downloaded and written into the other slot while the box is used;
# only the restart disturbs, and it comes when the person says so, or in the hours of /data/tv/when (night, day, any, off) while nobody watches.
# After that restart the box shows what it showed before: /data/tv/resume.
. /system/etc/tv/lib.sh
W=/data/tv/up; mkdir -p $W; chmod 700 $W; cd $W || { sleep 3600; exit; }
P=dev.kotik.tv; C=/data/data/$P/files; APK=/system/system_ext/priv-app/KotikTv/KotikTv.apk; PUB=/system/etc/tv/ota.pub
CUR=$(getprop ro.tv.build)
SRV=$(cat /data/tv/server 2>/dev/null || cat /system/etc/tv/server 2>/dev/null); SRV=${SRV%/}; BASE=$SRV/$CUR
on() { [ -n "$SRV" ] && [ -s $PUB ]; }
# number of the box for phones in the home network (tvdial): made once on this machine, a disk copied into another machine gets a new one
hw=$(cat /sys/class/dmi/id/product_uuid /sys/class/dmi/id/board_serial 2>/dev/null | sha256sum | cut -c1-16)
if [ ! -s /data/tv/id ] || [ "$(cat /data/tv/id.hw 2>/dev/null)" != "$hw" ]; then
  tr -d '\n-' < /proc/sys/kernel/random/uuid > /data/tv/id; echo $hw > /data/tv/id.hw
fi
wire() { ip -4 -o addr show up 2>/dev/null | sed -nE 's/^[0-9]+: ((eth|wlan)[0-9]+) .*/\1/p' | sort | head -1; }
get() { curl -sS -L --connect-timeout 20 "$@" 2>$W/err; }
val() { sed -n "s/^$1=//p" m.txt | head -1; }
state() { # status [k=v lines]
  [ -d /data/data/$P ] || return
  mkdir -p $C
  { echo "status=$1"; shift; echo "cur=$CUR"; echo "checked=$(cat checked 2>/dev/null)"; echo "name=$(cat /data/tv/name 2>/dev/null || echo "ТВ-приставка")"; echo "when=$(when)"; for x in "$@"; do printf "%s\n" "$x"; done
    [ -f m.txt ] && { echo "new=$(val ver)"; echo "size=$(val size)"; sed -n '/^notes/p' m.txt; }; } > $C/state.tmp
  chown $(stat -c %u:%g /data/data/$P) $C $C/state.tmp; restorecon $C $C/state.tmp 2>/dev/null; mv $C/state.tmp $C/state
}
when() { cat /data/tv/when 2>/dev/null || echo night; }
none() { if on; then state none "msg=$(cat lastmsg 2>/dev/null)"; else state off; fi; }
again() { if [ -f target ]; then state applied; elif [ -f ready ]; then state ready; elif [ -f m.txt ]; then state available; else none; fi; }
genuine() { CLASSPATH=$APK app_process /system/bin $P.Verify $PUB $W/n.sig $W/n.txt 2>/dev/null | grep -q VERIFIED; }
check() {
  on || { state off; return; }
  [ ! -f target ] || { again; return; }   # it waits for the restart, nothing newer fits this version
  date +%s > lastcheck; state checking; rm -f n.txt n.sig
  c=$(get -m 60 -o n.txt -w '%{http_code}' $BASE/m.txt); date '+%d.%m.%Y %H:%M' > checked
  if [ "$c" = 404 ]; then rm -f m.txt pkg.tgz ready; none; return; fi
  if [ "$c" != 200 ]; then echo "$(date '+%F %T') $c $(tail -1 err | cut -c1-160)" >> net.log; tail -40 net.log > net.t; mv net.t net.log; state error "msg=net"; return; fi
  get -m 60 -o n.sig $BASE/m.sig
  if ! genuine; then rm -f m.txt; state error "msg=sign"; return; fi
  if [ "$(sed -n 's/^base=//p' n.txt)" != "$CUR" ] || [ "$(sed -n 's/^device=//p' n.txt)" != tvbox ]; then state error "msg=base"; return; fi
  [ "$(sed -n 's/^sha256=//p' n.txt)" = "$(val sha256)" ] || rm -f pkg.tgz ready tryinst trydown; mv n.txt m.txt
  if [ -f ready ]; then state ready; else state available; fi
}
download() {
  [ -f m.txt ] || { check; [ -f m.txt ] || return; }
  S=$(val size); H=$(val sha256)
  free=$(df -k /data | tail -1 | awk '{print $4}'); [ $((S/1024*4+500000)) -lt $free ] || { state error "msg=space"; return; }
  t=0; while [ $t -lt 8 ]; do
    get -f -C - -o pkg.tgz --speed-limit 500 --speed-time 60 $BASE/pkg.tgz & j=$!
    while kill -0 $j 2>/dev/null; do z=$(stat -c %s pkg.tgz 2>/dev/null); state downloading "progress=$((${z:-0}*100/S))"; sleep 1; done; wait $j
    [ "$(stat -c %s pkg.tgz 2>/dev/null)" -ge "$S" ] 2>/dev/null && break; t=$((t+1)); sleep 5
  done
  if [ "$(sha256sum pkg.tgz 2>/dev/null | cut -c1-64)" = "$H" ]; then touch ready; state ready; else rm -f pkg.tgz; state error "msg=file"; fi
}
apply() { # writes the new version into the slot that does not run
  [ -f ready ] && [ "$(sha256sum pkg.tgz | cut -c1-64)" = "$(val sha256)" ] || { rm -f ready; check; return 1; }
  rm -rf x; mkdir x; tar -xzf pkg.tgz -C x || { state error "msg=unpack"; return 1; }
  [ -f x/apply.sh ] && [ -f x/list ] || { state error "msg=part"; return 1; }
  nice -n 15 ionice -c 3 sh x/apply.sh > apply.log 2>&1 & j=$!
  while kill -0 $j 2>/dev/null; do state installing "progress=$(cat progress 2>/dev/null)"; sleep 1; done
  if wait $j; then val ver > target; rm -rf x; state applied; else state error "msg=apply"; return 1; fi
}
remember() { # what is on the screen, for after the restart
  dumpsys window displays > win.t; dumpsys power > power.t
  f=$(grep -m1 'mFocusedApp=ActivityRecord' win.t); a=${f#* u0 }; c=${a%% *}; t=${a##* t}; t=${t%%[!0-9]*}
  { echo "at=$(date +%s)"; echo "pkg=${c%%/*}"; echo "task=$t"; grep -q 'mWakefulness=Awake' power.t && echo awake=1 || echo awake=0; } > /data/tv/resume
  if grep -q awake=1 /data/tv/resume; then cmd media_session dispatch pause; input keyevent 3; sleep 3; fi   # programs save their place when they leave the screen
}
bring_back() {
  [ -f /data/tv/resume ] || return; . /data/tv/resume; rm -f /data/tv/resume
  d=$(($(date +%s) - ${at:-0})); [ $d -ge 0 ] && [ $d -lt 1800 ] || return
  if [ "$pkg" != $P ] && [ -n "$pkg" ]; then
    r=$(CLASSPATH=$APK app_process /system/bin $P.Resume "${task:-0}" "$pkg" 2>/dev/null | tail -1)
    case $r in OK*) ;; *) for k in LEANBACK_LAUNCHER LAUNCHER; do n=$(cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.$k "$pkg" | tail -1); case $n in */*) am start -n "$n" >/dev/null 2>&1; break;; esac; done;; esac
    echo "$(date '+%F %T') $pkg $r" > resume.log
  fi
  [ "$awake" != 0 ] || { sleep 4; input keyevent 223; }
}
restart() { [ ! -f target ] || remember; state restart; sync; svc power reboot; sleep 60; setprop sys.powerctl reboot; sleep 60; }
install() { { [ -f target ] || apply; } && restart; }
idle() { # minutes: nobody touched the box for so long and nothing plays; a sleeping box is idle
  dumpsys power > power.t; grep -q 'mWakefulness=' power.t || return 1   # Android does not answer: not the time for a restart
  if grep -q 'mWakefulness=Awake' power.t; then
    a=$(sed -n 's/.*lastUserActivityTime=[0-9]* (\([0-9]*\) ms ago).*/\1/p' power.t | head -1); [ ${a:-0} -ge $(($1 * 60000)) ] || return 1
  fi
  dumpsys audio | grep 'AudioPlaybackConfiguration piid' | grep 'state:started' | grep -qv "u/pid:$(stat -c %u /data/data/$P)/" && return 1
  dumpsys media_session > power.t; [ -s power.t ] || return 1; grep -qE 'state=(PLAYING|3[, ])' power.t && return 1
  return 0
}
old() { d=$(($(date +%s) - $(cat $1 2>/dev/null || echo 0))); [ $d -ge $2 ] || [ $d -lt 0 ]; } # file with a time, seconds
hours() { h=$(date +%H); case $(when) in night) case $h in 03|04|05|06) return 0;; esac;; day) case $h in 1[0-5]) return 0;; esac;; any) return 0;; esac; return 1; }
auto() { # the way of a new version without the person
  if [ ! -f m.txt ] || [ "$(val ver)" = "$(cat failed 2>/dev/null)" ] || [ "$(when)" = off ]; then echo tvup > /sys/power/wake_unlock; return; fi
  echo tvup > /sys/power/wake_lock   # the box must not sleep deeply while an update is on its way
  if [ ! -f target ]; then
    if [ ! -f ready ]; then old trydown 3600 || return; date +%s > trydown; download; fi
    [ -f ready ] || return
    old tryinst 21600 || return
    date +%s > tryinst; apply || return
  fi
  if hours && idle 30; then echo "$(date '+%F %T') by itself $(cat target)" >> auto.log; restart; fi
}
minute() { on || return; if old lastcheck 21600; then check; fi; auto; }
kbd() { CLASSPATH=$APK app_process /system/bin $P.Kb >/dev/null 2>&1; }
rename() { # the launcher left the new name in files/name.new
  n=$(head -c 96 $C/name.new 2>/dev/null | tr -d '\r\n'); rm -f $C/name.new; [ -n "$n" ] || return
  echo "$n" > /data/tv/name; settings put global device_name "$n"
}
# picture size: "4k" is kept only after the person says that the picture is there (screenok), otherwise the launcher sends screen1080
screen() {
  echo $1 > /data/tv/screen; rm -f /data/tv/screen.new
  if [ $1 = 4k ]; then touch /data/tv/screen.new; wm density 640; else wm density reset; fi
  sync; setprop sys.powerctl reboot; sleep 60
}
while [ "$(getprop sys.boot_completed)" != 1 ]; do sleep 3; done
if cat /sys/class/drm/card*-*/modes 2>/dev/null | grep -q 3840x2160; then setprop sys.tv.can4k 1; fi
[ -f /data/tv/screen.new ] && setprop sys.tv.screen.new 1
rm -f $C/cmd; kbd; state starting; bring_back; n=0; while [ -z "$(wire)" ] && [ $n -lt 10 ]; do sleep 2; n=$((n+1)); done; sleep 15
# boot.sh writes the result 20 s after Android is up, on a slow start later than we get here
if [ -f target ]; then n=0; while [ ! -f /data/tv/result ] && [ $n -lt 60 ]; do sleep 5; n=$((n+1)); done; [ -f /data/tv/result ] || [ "$(cat target)" != "$CUR" ] || echo ok > /data/tv/result; fi
if [ -f /data/tv/result ]; then
  r=$(cat /data/tv/result); rm -f /data/tv/result; rm -rf x
  if [ -f target ]; then
    if [ "$r" = ok ] && [ "$(cat target)" = "$CUR" ]; then echo "done:$CUR" > lastmsg; rm -f m.txt pkg.tgz ready; else echo "back:$CUR" > lastmsg; cp target failed; rm -f pkg.tgz ready; fi
    rm -f target
  fi
fi
none; rm -f lastcheck; i=999999; BG=
busy() { [ -n "$BG" ] && kill -0 $BG 2>/dev/null; }
bg() { busy || { "$@" & BG=$!; }; }   # long work never stops the buttons
while true; do
  if [ -f $C/cmd ]; then
    c=$(head -c 24 $C/cmd | tr -d '\r\n'); rm -f $C/cmd
    case $c in
      check) bg check;; download) bg download;; install) bg install;; reboot) bg restart;;
      kbd) kbd;; name) rename; busy || again;;
      "when night"|"when day"|"when any"|"when off") echo ${c#when } > /data/tv/when; busy || again;;
      sleep) input keyevent 223;; restart) svc power reboot;; poweroff) svc power shutdown;;
      screen4k) screen 4k;; screen1080) screen 1080;; screenok) rm -f /data/tv/screen.new;;
    esac
  fi
  if [ $i -ge 20 ] && ! busy; then i=0; bg minute; fi
  i=$((i+1)); sleep 3
done
