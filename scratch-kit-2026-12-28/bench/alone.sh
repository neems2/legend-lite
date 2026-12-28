#!/usr/bin/env bash
# alone.sh <first round> <last round> <builds...>: the eight cells of the benchmark for these builds, side by side, a process or tab each, the order turned each round.
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
S0=/tmp/claude-0/s/042001204567/scratchpad; S=$S0/s6; B=$S/bench; OUT=${OUT:-$B/alone.txt}; cd /tmp; a=$1; z=$2; shift 2; builds=("$@"); n=${#builds[@]}
dir() { case $1 in now) echo $S/chrome/main4;; phase1) echo $S/chrome/p633b;; *) echo $S/chrome/$1;; esac; }
for round in $(seq $a $z); do for m in ${MODELS:-projects trading}; do for d in ${DOORS:-json lite}; do
  model=$B/$m.json; [ $d = lite ] && { model=$B/$m.pure; [ $m = projects ] && model=$S0/big/model.pure; }; kind=engine; [ $d = lite ] && kind=lite
  for h in jvm chrome; do case ${HOSTS:-both} in both|$h) for i in $(seq 0 $((n-1))); do b=${builds[$(((i+round)%n))]}
    if [ $h = jvm ]; then r=$($B/one.sh $b $d $model 60 2>&1 | tail -1 | cut -c1-70); else r=$(node $B/chrome-one.mjs $(dir $b)/$kind $model $d 6 15 2>&1 | tail -1 | cut -c1-70); fi
    echo "$h $b $d $m $round $r" >> $OUT; done;; esac; done
done; done; done
