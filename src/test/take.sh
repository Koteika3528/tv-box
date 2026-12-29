#!/bin/bash
# take.sh OUT.mp4 SECONDS: records the demo VM in native 4K while tour.sh runs
. "$(dirname "$0")/../env.sh"; cd "$W"; A="adb -s 127.0.0.1:5599"
(sudo timeout $(($2+8)) socat -u -b 4194304 unix-connect:run/raw - | ffmpeg -y -v warning -stats -use_wallclock_as_timestamps 1 -f rawvideo -pix_fmt rgb24 -s 3840x2160 -framerate 60 -thread_queue_size 4 -i - -an -vf scale=out_color_matrix=bt709:out_range=tv,format=yuv420p -fps_mode vfr -c:v libx264 -preset ultrafast -crf 15 -colorspace bt709 -color_primaries bt709 -color_trc bt709 $1) &
sleep 1; $A shell "timeout $(($2+2)) screenrecord --output-format=raw-frames --size 3840x2160 --time-limit $2 /dev/vport1p1" </dev/null &
sleep 1; $A shell sh /data/tour.sh </dev/null
wait; ffprobe -v error -show_entries stream=nb_frames,duration $1; echo TAKE-END
