#!/bin/bash
# t16-timer.sh <set> <a> <b> <rounds>: class queries resolved once, the lowering alone; orders alternate; per-statement medians
S=/tmp/claude-0/s/729287805208/scratchpad; cd $S/t1
q=$1; a=$2; b=$3; n=$4; tag=$(basename $q .tsv)-$a-$b
rm -f lbenchr.*.out
bash lbenchr.sh $q $a $b $n > /dev/null 2>&1; cat lbenchr.*.out > $S/t16-time-$tag.raw; rm -f lbenchr.*.out
python3 med.py $q $S/t16-time-$tag.raw $a $b > $S/t16-time-$tag.txt
echo "TIMED $tag $(date -u +%H:%M)"
