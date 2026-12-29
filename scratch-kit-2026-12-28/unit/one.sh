#!/usr/bin/env bash
# one.sh <classes> <tests dir> <test fqn...>: a few of core's compiled tests, with the stack of each failure
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
S=/tmp/claude-0/s/042001204567/scratchpad/s6; J=$S/bench/jdk/bin; c=$1; o=$2; shift 2; r=/tmp/claude-0/s/042001204567/scratchpad/wt/ops
cp=$c:$(ls $S/unit/jars/*.jar $S/unit/lib/*.jar | tr '\n' ':')
cd $r/core && $J/java -Xss16m -Xmx2600m ${OPTS:-} -Duser.timezone=GMT -Dlegend.duckdb.library=$S/unit/duck/libduckdb_java.so_linux_amd64 -cp "$o:$cp:$r/core/src/main/resources:$r/core/src/main/edge:$r/core/src/test/resources:$S/unit/res" RunTest "$@" 2>&1
