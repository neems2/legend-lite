#!/usr/bin/env bash
# cpu.sh <build> <projects|trading> <json|lite> <warm> <compiles> <out.jfr>
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS; S=/tmp/claude-0/s/042001204567/scratchpad/s6; B=$S/bench; O=$B/jvm/$1; J=$B/jdk/bin; jars=$(ls $S/time/jars/*.jar | tr '\n' ':'); m=$B/$2.json; [ $3 = lite ] && { m=$B/trading.pure; [ $2 = projects ] && m=$S/../big/model.pure; }
$J/java -Xmx6g -Xss16m -Duser.timezone=GMT -XX:FlightRecorderOptions=stackdepth=200 -cp "$S/cpu/$1:$O/classes:$O/src/core/src/main/resources:$O/src/core/src/main/edge:$jars" Cpu $3 $m $4 $5 $6 2>&1 | tail -1
