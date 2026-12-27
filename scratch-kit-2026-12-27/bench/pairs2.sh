#!/usr/bin/env bash
# pairs2.sh <A> <B> <model> <lite|engine|json> <launches> <pairs> <kind>: pairs.sh twice at the same moment, two cores and its own seeds each; each tab compiles A and B in turn
S=/tmp/claude-0/s/042001204567/scratchpad/s6; B=$S/bench; cd /tmp; o=$B/pair2-$(basename $3 | tr '.' '-')-$4-$1-$2
half() { : > $o.$1; for l in $(seq 1 $8); do RAW=1 GC=1 taskset -c $2 node $B/pair.mjs $S/chrome/$4/${10} $S/chrome/$5/${10} $6 $7 10 $9 $((l*31+$3)) >> $o.$1 2>&1; done; }
half 1 0,1 7 "$@" & half 2 2,3 1013 "$@" & wait
cat $o.1 $o.2 > $o.both; for f in 1 2 both; do echo "$f: $1 -> $2 $(basename $3) $4 $(python3 $B/pairstat.py $o.$f)"; done
