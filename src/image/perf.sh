#!/system/bin/sh
# The box runs from the mains: no slow start when a key is pressed
for g in /sys/devices/system/cpu/cpufreq/policy*; do
  echo performance > $g/scaling_governor
  echo performance > $g/energy_performance_preference
done 2>/dev/null
for c in /sys/class/drm/card*/gt/gt0; do
  [ -f $c/rps_max_freq_mhz ] || continue
  m=$(cat $c/rps_max_freq_mhz); echo $((m * 6 / 10 / 50 * 50)) > $c/rps_min_freq_mhz
done 2>/dev/null
