#!/bin/bash
# testclips.sh [SOURCE]: two short 1080p60 clips for the video check on the box (Clip.java), to wp in the work folder.
# Without SOURCE a moving test picture is drawn.
set -eu; . "$(dirname "$0")/../env.sh"; O=$W/wp; mkdir -p "$O"; F="scale=1920:1080:force_original_aspect_ratio=increase,crop=1920:1080,setsar=1,fps=60,format=yuv420p"
if [ -n "${1:-}" ]; then I=(-i "$1"); else I=(-f lavfi -i "testsrc2=s=1920x1080:r=60"); fi
nice ffmpeg -y -v error "${I[@]}" -t 6 -vf "$F" -an -map_metadata -1 -c:v libx264 -preset slow -b:v 8M -maxrate 10M -bufsize 10M -profile:v high -level 4.2 -g 120 -movflags +faststart "$O/test-h264.mp4" &
nice ffmpeg -y -v error "${I[@]}" -t 6 -vf "$F" -an -map_metadata -1 -c:v libvpx-vp9 -b:v 6M -maxrate 8M -row-mt 1 -cpu-used 4 -deadline good -g 120 "$O/test-vp9.webm" &
wait; ls -la "$O"/test-*; echo CLIPS-END
