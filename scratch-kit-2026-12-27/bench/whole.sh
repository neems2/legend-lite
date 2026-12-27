#!/usr/bin/env bash
# whole.sh: one fresh table of everything: December 23's build, main as it is (m662), 707's (views), and legend-engine on JSON.
# Every cell in a process or a browser tab of its own, one at a time, the builds' order turned each round.
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
S0=/tmp/claude-0/s/042001204567/scratchpad; S=$S0/s6; B=$S/bench; OUT=$B/whole.txt; : > $OUT; cd /tmp
while pgrep -f viewsmore.sh > /dev/null; do sleep 2; done
builds=(start m662 views)
for round in 1 2 3 4 5; do
  for m in projects trading; do
    echo "jvm legend-engine json $m $round $($B/ej/run.sh time $B/$m.json 60 2>&1 | tail -1 | cut -c1-150)" >> $OUT
    for d in json lite; do
      [ $d = lite ] && [ $round -gt 3 ] && continue
      model=$B/$m.json; kind=engine; [ $d = lite ] && { kind=lite; model=$B/$m.pure; [ $m = projects ] && model=$S0/big/model.pure; }
      for i in 0 1 2; do b=${builds[$(((i+round)%3))]}; echo "jvm $b $d $m $round $($B/one.sh $b $d $model 60 2>&1 | tail -1 | cut -c1-120)" >> $OUT; done
      for i in 0 1 2; do b=${builds[$(((i+round)%3))]}; echo "chrome $b $d $m $round $(node $B/chrome-one.mjs $S/chrome/$b/$kind $model $d 6 15 2>&1 | tail -1 | cut -c1-140)" >> $OUT; done
    done
  done
done
echo finished >> $OUT
