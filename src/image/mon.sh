#!/bin/bash
# mon.sh "command": QEMU monitor; mon.sh shot NAME: screenshot to www-ready PNG
. "$(dirname "$0")/../env.sh"
mkdir -p "$W/shots"
m() { (printf '%s\n' "$1"; sleep 1) | sudo socat - unix-connect:$W/run${VM:-}/mon | tail -n +2 > $W/mon.out; }
if [ "$1" = shot ]; then m "screendump $W/run$VM/s.ppm"; sleep 1; sudo chmod 644 $W/run$VM/s.ppm; python3 -c "
from PIL import Image; Image.open('$W/run$VM/s.ppm').resize((960,540)).convert('RGB').save('$W/shots/$2.jpg',quality=75)"; ls -l $W/shots/$2.jpg; else m "$1"; fi
