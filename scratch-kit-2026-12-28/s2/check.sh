#!/usr/bin/env bash
# check.sh <name>: the build cg-<name> against main (t7b): the four files of random models, then the big answers
S=/tmp/claude-0/s/042001204567/scratchpad/s6; n=$1; cd $S/fuzz
SCRIPTS=$S/scripts1 bash $S/full.sh $S/cg-$n/classes /tmp/claude-0/s/042001204567/scratchpad/wt/ops $S/fa/$n > $S/fa-$n.said 2>&1
echo "big models and worked programs: $(diff $S/fa/main/answers $S/fa/$n/answers | grep -c '^[<>]') lines differ of $(wc -l < $S/fa/$n/answers)"
bash $S/s2/rand.sh t7b $S/cg-t7b/classes $n $S/cg-$n/classes g901 g902 p-lines p-rows
bash $S/s2/real.sh t7b $n g901 g902 p-lines p-rows
python3 $S/s2/flips.py t7b $n g901 g902 p-lines p-rows
date -u +%H:%M:%S
