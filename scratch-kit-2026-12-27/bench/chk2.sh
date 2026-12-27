#!/usr/bin/env bash
B=/tmp/claude-0/s/042001204567/scratchpad/s6/bench; o=$B/chk2.txt; : > $o; P=$B/projects.json; T=$B/trading.json
$B/pairj.sh now now $P json 4 30 >> $o 2>&1; $B/pairj.sh now p628n $P json 4 30 >> $o 2>&1; $B/pairj.sh now p633c $P json 4 30 >> $o 2>&1
$B/pairj.sh now p628n $T json 4 30 >> $o 2>&1; $B/pairj.sh now p633c $T json 4 30 >> $o 2>&1; echo done >> $o
