#!/bin/bash
# sc.sh NAME: screenshot over adb, shots/NAME.jpg
. "$(dirname "$0")/../env.sh"; cd "$W"; mkdir -p shots; adb -s 127.0.0.1:5599 exec-out screencap -p > sc.png </dev/null
python3 -c "from PIL import Image; Image.open('sc.png').convert('RGB').save('shots/$1.jpg',quality=88)"
