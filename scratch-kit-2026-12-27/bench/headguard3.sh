#!/usr/bin/env bash
# the guard step's last commit against 707: JSON in Chromium
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
B=/tmp/claude-0/s/042001204567/scratchpad/s6/bench; o=$B/headguard3.txt; : > $o
$B/pairs.sh views guard3 $B/projects.json json 8 24 engine >> $o
$B/pairs.sh views guard3 $B/trading.json json 8 24 engine >> $o
echo done >> $o
