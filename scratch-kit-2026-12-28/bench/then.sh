#!/usr/bin/env bash
B=/tmp/claude-0/s/042001204567/scratchpad/s6/bench; while pgrep -f "bench/alone.sh" > /dev/null; do sleep 2; done
$B/more.sh 7 12 json projects now p628n p633c; L=1; $B/pairs.sh p628n p633c $B/projects.json json 6 24 engine >> $B/final2.txt 2>&1; echo done >> $B/final2.txt
