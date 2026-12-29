#!/usr/bin/env bash
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
c=$1; shift; cp=$c:$(ls /tmp/claude-0/s/042001204567/scratchpad/s6/time/jars/*.jar | tr '\n' ':')
/tmp/claude-0/s/042001204567/scratchpad/s6/bench/jdk/bin/java -Xss16m $OPTS -XX:TieredStopAtLevel=1 -cp "/tmp/claude-0/s/042001204567/scratchpad/s6/mj/sql:$cp:/tmp/claude-0/s/042001204567/scratchpad/wt/ops/core/src/main/resources:/tmp/claude-0/s/042001204567/scratchpad/wt/ops/core/src/main/edge" Stack "$@" 2>&1
