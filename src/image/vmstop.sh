#!/bin/bash
. "$(dirname "$0")/../env.sh"; P=$(sudo cat $W/run$VM/pid 2>/dev/null); [ -n "$P" ] && sudo kill $P 2>/dev/null; for i in 1 2 3 4 5 6; do sudo kill -0 $P 2>/dev/null || break; sleep 1; done; true
