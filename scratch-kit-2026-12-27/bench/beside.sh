#!/usr/bin/env bash
# beside.sh <A> <B> <out> <door:model:rounds ...>: both builds at the same moment, a process and two cores each, the cores swapped every round: what slows the machine slows both
S0=/tmp/claude-0/s/042001204567/scratchpad; B=$S0/s6/bench; a=$1; b=$2; out=$3; shift 3; : > $out
for cell in "$@"; do IFS=: read d m n <<< "$cell"; f=$B/$m.json; [ $d = lite ] && { f=$B/$m.pure; [ $m = projects ] && f=$S0/big/model.pure; }
  for r in $(seq 1 $n); do x=0,1; y=2,3; [ $((r % 2)) = 0 ] && { x=2,3; y=0,1; }
    taskset -c $x $B/one.sh $a $d $f 60 2>&1 | tail -1 | cut -c1-60 > $out.a & taskset -c $y $B/one.sh $b $d $f 60 2>&1 | tail -1 | cut -c1-60 > $out.b & wait
    echo "$d $m $r | $(cat $out.a) | $(cat $out.b)" >> $out; done; done
