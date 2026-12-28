#!/usr/bin/env bash
# run.sh <name> <lite|json> <projects|trading> [warm] [runs] [cores]
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
S0=/tmp/claude-0/s/042001204567/scratchpad; S=$S0/s6; B=$S/bench; jars=$(ls $S/time/jars/*.jar | tr '\n' ':'); o=$S/clk/$1; f=$B/$3.json; [ $2 = lite ] && { f=$B/$3.pure; [ $3 = projects ] && f=$S0/big/model.pure; }
taskset -c ${6:-0,1} $B/jdk/bin/java -Xmx5g -Xss16m -Dtop=${TOP:-45} -Duser.timezone=GMT -cp "$o/classes:$o/src/core/src/main/resources:$o/src/core/src/main/edge:$jars" ClkCheck $2 $f ${4:-60} ${5:-40} 2>&1
