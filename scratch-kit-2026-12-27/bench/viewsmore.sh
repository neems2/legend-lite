#!/usr/bin/env bash
# 707 against main, the cases that read within 3% of level in the first run: more launches, more rounds
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
B=/tmp/claude-0/s/042001204567/scratchpad/s6/bench; S0=/tmp/claude-0/s/042001204567/scratchpad; o=$B/viewsmore.txt; : > $o; cd /tmp
$B/pairs.sh views m662 $B/projects.json json 8 24 engine >> $o
a=$B/aloneviewsmore.txt; : > $a; bs=(m662 views)
for r in 7 8 9 10 11 12 13 14; do for i in 0 1; do b=${bs[$(((i+r)%2))]}
echo "jvm $b lite projects $r $($B/one.sh $b lite $S0/big/model.pure 60 2>&1 | tail -1 | cut -c1-70)" >> $a
echo "jvm $b lite trading $r $($B/one.sh $b lite $B/trading.pure 60 2>&1 | tail -1 | cut -c1-70)" >> $a
done; done
python3 $B/alone.py $a m662 views >> $o
echo done >> $o
