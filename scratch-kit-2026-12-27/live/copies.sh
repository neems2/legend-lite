#!/usr/bin/env bash
# copies.sh <build>: how many strings alive during a lite check are copies, on both large models (the fullest of six moments)
S0=/tmp/claude-0/s/042001204567/scratchpad; S=$S0/s6; B=$S/bench; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS; jars=$(ls $S/time/jars/*.jar | tr '\n' ':'); O=$B/jvm/$1
run(){ taskset -c $1 $B/jdk/bin/java -Xmx3g -Xss16m -Duser.timezone=GMT -cp "$O/classes:$O/src/core/src/main/resources:$O/src/core/src/main/edge:$jars" OneCheck lite $2 100000 > /dev/null 2>&1 & p=$!; sleep 8; best=0
  for i in 1 2 3 4 5 6; do sleep 0.$((RANDOM%9+1)); rm -f $3.now; $B/jdk/bin/jcmd $p GC.heap_dump $3.now > /dev/null 2>&1; z=$(stat -c %s $3.now); [ $z -gt $best ] && { best=$z; mv $3.now $3.top; }; done; kill $p; rm -f $3.now
  echo "$(basename $3) $((best/1000000)) MB: $($B/jdk/bin/java -Xmx3g -cp $S/live Names $3.top)"; rm -f $3.top; }
(run 0,1 $S0/big/model.pure $S/live/projects > $S/live/n1.txt 2>&1 & run 2,3 $B/trading.pure $S/live/trading > $S/live/n2.txt 2>&1 & wait) 2>/dev/null; cut -c1-620 $S/live/n1.txt $S/live/n2.txt
