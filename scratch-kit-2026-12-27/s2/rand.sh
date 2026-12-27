#!/usr/bin/env bash
# rand.sh <name of a> <classes of a> <name of b> <classes of b> <model files...>: both builds' answers of random models, compared
S=/tmp/claude-0/s/042001204567/scratchpad/s6; export SCRIPTS=$S/scripts1; cd $S/fuzz; a=$1; ca=$2; b=$3; cb=$4; shift 4
for m in "$@"; do t=$(date +%s)
[ -s $m.$a ] || bash $S/fuzz/run.sh $ca $S/fuzz/$m.txt $S/fuzz/$m.$a 4 > $m.$a.said 2>&1
bash $S/fuzz/run.sh $cb $S/fuzz/$m.txt $S/fuzz/$m.$b 4 > $m.$b.said 2>&1
echo "$m: $(grep -c '^== ' $m.$a) and $(grep -c '^== ' $m.$b) models, $(wc -l < $m.$a) and $(wc -l < $m.$b) lines, $(diff $m.$a $m.$b | grep -c '^[<>]') differ, $(( $(date +%s)-t )) s"; done
