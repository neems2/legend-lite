#!/usr/bin/env bash
B=/tmp/claude-0/s/042001204567/scratchpad/s6/bench; : > $B/chk.txt
$B/pairj.sh now now $B/projects.json json 1 40 >> $B/chk.txt 2>&1; $B/pairj.sh p633c now $B/projects.json json 1 40 >> $B/chk.txt 2>&1; $B/pairj.sh now p628n $B/projects.json json 2 40 >> $B/chk.txt 2>&1; $B/pairj.sh now p628n $B/trading.json json 2 40 >> $B/chk.txt 2>&1; echo done >> $B/chk.txt
