#!/usr/bin/env bash
# cells.sh <builds...>: one compile of each of the four cells, counted, for each build; four at a time
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
S0=/tmp/claude-0/s/042001204567/scratchpad; S=$S0/s6; B=$S/bench; J=$B/jdk/bin; jars=$(ls $S/time/jars/*.jar | tr '\n' ':'); mkdir -p $S/plancount/cells; cd $S/plancount
for b in "$@"; do R=$B/jvm/$b; CP="$R/classes:$R/src/core/src/main/resources:$R/src/core/src/main/edge:$jars"
  for c in "json projects $B/projects.json" "json trading $B/trading.json" "lite projects $S0/big/model.pure" "lite trading $B/trading.pure"; do set -- $c
    $J/java -Xint -Xmx3g -Xss512m -Duser.timezone=GMT -javaagent:work.jar -cp "work.jar:$CP" Work count $1 $3 cells/$b-$1-$2.txt > cells/$b-$1-$2.log 2>&1 &
  done; wait; done; echo finished > cells/done
