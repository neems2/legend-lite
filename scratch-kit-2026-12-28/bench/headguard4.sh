#!/usr/bin/env bash
# the guard step's head against 707: headguard4.sh <json|lite|jvm>..
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
B=/tmp/claude-0/s/042001204567/scratchpad/s6/bench; o=$B/headguard4.txt
for k in "$@"; do case $k in
json) $B/pairs.sh views guard4 $B/projects.json json 8 24 engine >> $o; $B/pairs.sh views guard4 $B/trading.json json 8 24 engine >> $o;;
lite) $B/pairs.sh views guard4 $B/../../big/model.pure lite 6 16 lite >> $o; $B/pairs.sh views guard4 $B/trading.pure lite 6 16 lite >> $o;;
jvm) HOSTS=jvm OUT=$B/aloneguard4all.txt $B/alone.sh 1 10 views guard4; python3 $B/alone.py $B/aloneguard4all.txt views guard4 >> $o;;
esac; echo "done $k" >> $o; done
