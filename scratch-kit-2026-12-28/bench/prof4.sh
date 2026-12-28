#!/usr/bin/env bash
# prof4.sh <first> <last> <model.json> <module name>..: one profile a launch, the modules in turn, their order turned each round: bench/pr-<model>-<name>-<n>.cpuprofile; then the collector's trace
S0=/tmp/claude-0/s/042001204567/scratchpad; S=$S0/s6; B=$S/bench; cd /tmp; f=$1; l=$2; m=$3; shift 3; mn=$(basename $m .json); names=("$@")
for r in $(seq $f $l); do k=${#names[@]}; for i in $(seq 0 $((k-1))); do n=${names[$(((i+r)%k))]}
  INTERVAL=500 node $S0/wasmbench/chrome-prof-json.mjs $S/chrome/$n/named $m 30 $B/pr-$mn-$n-$r.cpuprofile > $B/pr-$mn-$n-$r.log 2>&1 || echo "failed $n $r"
  [ -n "$TRACE" ] && echo "$r $n $(node $B/gc-trace.mjs $S/chrome/$n/named $m json 6 20)" >> $B/gc-$mn.txt
done; done; echo "done $mn $f-$l"
