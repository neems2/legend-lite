#!/usr/bin/env bash
# both.sh <models> : main's and step 1's answers of a file of models, at once
S=/tmp/claude-0/s/042001204567/scratchpad/s6; W=/tmp/claude-0/s/042001204567/scratchpad/wt/p633; cd $S/fuzz/gap
./run.sh $S/cg-m1/classes /tmp/claude-0/s/042001204567/scratchpad/land $1 $1.main 2 > $1.main.log 2>&1 &
./run.sh $S/cg-s1/classes $W $1 $1.s1 2 > $1.s1.log 2>&1 &
wait
for b in main s1; do echo "== $b"; python3 judge.py $1.$b; done
