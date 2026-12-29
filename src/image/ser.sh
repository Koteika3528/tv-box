#!/bin/bash
# ser.sh "cmd" [sec]: run a shell command on the VM serial console
. "$(dirname "$0")/../env.sh"
(printf '\n%s\n' "$1"; sleep "${2:-3}") | sudo timeout 40 socat - unix-connect:$W/run$VM/ser | tr -d '\r' | sed 's/\x1b\[[0-9;]*[A-Za-z]//g'
