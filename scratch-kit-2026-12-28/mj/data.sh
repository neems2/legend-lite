#!/usr/bin/env bash
# data.sh <classes> <models…>: each association on rows, against pairs made apart from it (SHOW=1: every answer)
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
S=/tmp/claude-0/s/042001204567/scratchpad/s6; c=$1; shift; r=/tmp/claude-0/s/042001204567/scratchpad/wt/ops
$S/bench/jdk/bin/java -Xss16m -Xmx2000m -XX:TieredStopAtLevel=1 -Duser.timezone=GMT $OPTS -Dlegend.duckdb.library=$S/unit/duck/libduckdb_java.so_linux_amd64 -cp "$S/mj/data:$c:${T:-$S/unit/tq1}:$(ls $S/unit/jars/*.jar $S/unit/lib/*.jar | tr '\n' ':'):$r/core/src/main/resources:$r/core/src/main/edge:$r/core/src/test/resources:$S/unit/res" Data "$@" 2>&1 | grep -a -v "^WARNING\|^$"
