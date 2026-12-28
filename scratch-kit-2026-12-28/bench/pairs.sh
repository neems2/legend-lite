#!/usr/bin/env bash
# pairs.sh <A> <B> <model> <lite|engine|json> <launches> <pairs> [kind of module: named|engine|lite]: pair.mjs over several launches, then pairstat
S=/tmp/claude-0/s/042001204567/scratchpad/s6; B=$S/bench; cd /tmp; k=${7:-named}; o=$B/pair-$(basename $3 | tr '.' '-')-$4-$1-$2-$k.txt; : > $o
for l in $(seq 1 $5); do RAW=1 GC=1 node $B/pair.mjs $S/chrome/$1/$k $S/chrome/$2/$k $3 $4 10 $6 $((l*31)) >> $o 2>&1; done; echo "$1 -> $2 $(basename $3) $4 $(python3 $B/pairstat.py $o)"
