#!/bin/bash
# rec.sh NAME MINUTES: every 30 s the heaviest processes of the VM go to rec-NAME.log
. "$(dirname "$0")/../env.sh"; cd "$W"; A="adb -s 127.0.0.1:5599"; : > rec-$1.log
for ((i=0;i<$2*2;i++)); do
 $A shell 'echo "## up $(cut -d" " -f1 /proc/uptime) load $(cut -d" " -f1-3 /proc/loadavg)"; top -b -n 1 -m 4 | grep -E "cpu|^ *[0-9]" | sed -E "s/ +/ /g" | cut -c1-110' >> rec-$1.log 2>&1 </dev/null
 sleep 29
done; echo REC-END >> rec-$1.log
