#!/system/bin/sh
# Points the sound HAL at the right output. The policy knows only the "speaker" (see mk.d/run.sh), so this is the only place that decides where sound goes.
# persist.tv.audio = auto (default; old "hdmi" means the same) | jack | hdmi.CARD.DEVICE. A chosen screen that is not there: as auto until it is back.
# For the launcher: sys.tv.audio = what is used now, sys.tv.audio.list = what there is, sys.tv.audio.name.CARD.DEVICE = name of the screen
last=; list=
screens() { # HDMI and DP outputs whose screen can play sound: the driver has its ELD (name and formats) only then
  for c in /proc/asound/card[0-9]*; do
    n=${c##*card}
    for x in 3 7 8 9 10 11 12 13; do
      [ -d $c/pcm${x}p ] || continue
      # the name has quotes, they must reach amixer
      e=$(alsa_amixer -c $n cget "iface=PCM,name='ELD',device=$x" 2>/dev/null | sed -n 's/^ *: values=//p')
      case $e in 0x*) ;; *) continue ;; esac
      echo "hdmi.$n.$x"
      set -- $(echo $e | tr , ' '); [ $# -gt 20 ] || continue
      k=$(( $5 & 31 )); shift 20; s=
      while [ $k -gt 0 ] && [ $# -gt 0 ]; do s="$s\\x${1#0x}"; k=$((k-1)); shift; done
      s=$(printf "$s" | tr -dc 'A-Za-z0-9 ._+-')
      [ "$(getprop sys.tv.audio.name.$n.$x)" = "$s" ] || setprop sys.tv.audio.name.$n.$x "$s"
    done
  done
}
port() { # the first HDMI output, when no screen says that it can play
  for c in /proc/asound/card[0-9]*; do for x in 3 7 8 9 10 11 12 13; do [ -d $c/pcm${x}p ] && { echo "hdmi.${c##*card}.$x"; return; }; done; done
}
jack() {
  for c in /proc/asound/card[0-9]*; do [ -d $c/pcm0p ] && ! grep -qi hdmi $c/pcm0p/info && { echo "jack.${c##*card}.0"; return; }; done
}
while :; do
  H=$(screens); J=$(jack); l=$(echo $H $J)
  [ "$l" = "$list" ] || { list=$l; setprop sys.tv.audio.list "$l"; }
  want=$(getprop persist.tv.audio); to=
  case $want in
    jack) to=$J ;;
    hdmi.*) case " $l " in *" $want "*) to=$want ;; esac ;;
  esac
  if [ -z "$to" ]; then # auto: a screen with sound; the one in use stays while it is there
    case " $(echo $H) " in *" $last "*) [ -n "$last" ] && to=$last ;; esac
    [ -n "$to" ] || to=${H%%[!a-z0-9.]*}
    # a screen without sound is plugged in: headphones. No screen at all (the TV is off): nothing changes
    if [ -z "$to" ]; then if grep -q '^connected' /sys/class/drm/card*-*/status 2>/dev/null; then to=$J; else to=$last; fi; fi
    [ -n "$to" ] || to=$(port); [ -n "$to" ] || to=$J
  fi
  if [ -n "$to" ] && [ "$to" != "$last" ]; then
    d=${to##*.}; n=${to#*.}; n=${n%.*}; h=0
    # HDMI outputs come up muted
    case $to in hdmi*) h=1; for i in 0 1 2 3 4 5 6 7; do alsa_amixer -q -c $n set "IEC958,$i" on 2>/dev/null; done ;; esac
    for p in speaker headphone hdmi; do setprop hal.audio.out.$p pcmC${n}D${d}p; done
    # the HAL gives the speaker an HDMI device only with this one; without it the sound goes to the jack, or nowhere at all
    setprop hal.audio.primary.hdmi $h
    setprop sys.tv.audio "$to"
    setprop ctl.restart audioserver   # also at the start: the HAL is up earlier than we are and has already chosen the jack
    last=$to
  fi
  i=0; while [ $i -lt 6 ] && [ "$(getprop persist.tv.audio)" = "$want" ]; do sleep 0.5; i=$((i+1)); done   # a choice in the settings works at once
done
