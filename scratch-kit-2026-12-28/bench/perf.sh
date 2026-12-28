#!/usr/bin/env bash
# perf.sh <A> <B> <jvm rounds> <browser launches>: exact counts, then the JVM's rounds, then Chromium's pairs, of two builds that exist; nothing else may run
S0=/tmp/claude-0/s/042001204567/scratchpad; S=$S0/s6; B=$S/bench; a=$1; b=$2; o=$B/perf-$a-$b; rm -rf $o; mkdir -p $o
$S/plancount/cells.sh $a $b > $o/cells.out 2>&1; echo "counts $(date +%H:%M)"
for c in json-projects json-trading lite-projects lite-trading; do echo "$c  $a: $(tail -1 $S/plancount/cells/$a-$c.log | cut -c1-110)  |  $b: $(tail -1 $S/plancount/cells/$b-$c.log | cut -c1-110)"; done | tee $o/counts.txt
HOSTS=jvm OUT=$o/jvm.txt $B/alone.sh 1 $3 $a $b; echo "jvm $(date +%H:%M)"; python3 $B/alone.py $o/jvm.txt $a $b | tee $o/jvm.sum
for c in "$B/projects.json json engine" "$B/trading.json json engine" "$S0/big/model.pure lite lite" "$B/trading.pure lite lite"; do set -- $c $4; $B/pairs.sh $a $b $1 $2 ${4:-3} 12 $3; done | tee $o/chrome.sum
echo "finished $(date +%H:%M)"
