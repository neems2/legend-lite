#!/usr/bin/env bash
# more.sh <first> <last> <door> <model name> <builds..>: more JVM rounds of one cell, in alone2.txt's form
B=/tmp/claude-0/s/042001204567/scratchpad/s6/bench; a=$1; z=$2; d=$3; m=$4; shift 4; bs=("$@"); n=${#bs[@]}; f=$B/$m.json
for r in $(seq $a $z); do for i in $(seq 0 $((n-1))); do b=${bs[$(((i+r)%n))]}; echo "jvm $b $d $m $r $($B/one.sh $b $d $f 60 2>&1 | tail -1 | cut -c1-70)" >> $B/alone2.txt; done; done
