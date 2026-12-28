#!/usr/bin/env bash
# prof.sh <jvm build> <lite|json> <projects|trading> <out> [cores]: samples of repeated checks, 1 ms apart, stacks 128 deep
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
S0=/tmp/claude-0/s/042001204567/scratchpad; S=$S0/s6; B=$S/bench; jars=$(ls $S/time/jars/*.jar | tr '\n' ':'); c=$1
f=$B/$3.json; [ $2 = lite ] && { f=$B/$3.pure; [ $3 = projects ] && f=$S0/big/model.pure; }
cat > $S/jfr/prof.jfc <<'X'
<?xml version="1.0" encoding="UTF-8"?>
<configuration version="2.0"><event name="jdk.ExecutionSample"><setting name="enabled">true</setting><setting name="period">1 ms</setting></event></configuration>
X
mkdir -p $S/jfr/cls-$4; $B/jdk/bin/javac -nowarn -proc:none -cp "$c/classes:$jars" -d $S/jfr/cls-$4 $S/jfr/Prof.java
taskset -c ${5:-0,1} $B/jdk/bin/java -Xmx5g -Xss16m -XX:FlightRecorderOptions=stackdepth=256 -Duser.timezone=GMT -cp "$S/jfr/cls-$4:$c/classes:$c/src/core/src/main/resources:$c/src/core/src/main/edge:$jars" Prof $2 $f ${WARM:-60} ${RUNS:-150} $S/jfr/prof.jfc $S/jfr/$4.jfr 2>&1
