#!/bin/bash
# wallpaper.sh SOURCE: the clip in two sizes and its first frame as the still picture, to wp in the work folder.
# SOURCE must already be a seamless loop, 3840x2160 (10-15 s are enough). No video comes with this project: take your own.
set -eu; . "$(dirname "$0")/../env.sh"; I=$1; O=$W/wp; mkdir -p "$O"
T="-an -map_metadata -1 -colorspace bt709 -color_primaries bt709 -color_trc bt709 -color_range tv -movflags +faststart"
nice ffmpeg -y -v error -i "$I" -vf "scale=1920:1080:flags=lanczos,format=yuv420p" -c:v libx264 -preset slow -crf 17 -maxrate 25M -bufsize 25M -profile:v high -level 4.2 -g 60 $T "$O/wall.mp4" &
nice ffmpeg -y -v error -i "$I" -vf "format=yuv420p" -c:v libx265 -preset medium -crf 20 -x265-params "vbv-maxrate=30000:vbv-bufsize=30000:keyint=60:log-level=error" -profile:v main -tag:v hvc1 $T "$O/wall4k.mp4" &
ffmpeg -y -v error -i "$I" -frames:v 1 -vf scale=1920:1080:flags=lanczos -q:v 2 "$O/wall.jpg"
wait; for f in wall wall4k; do ls -la "$O/$f.mp4"; ffprobe -v error -show_entries stream=codec_name,profile,level,width,height,r_frame_rate,nb_frames,bit_rate -of csv=p=0 "$O/$f.mp4"; done; echo WALL-END
