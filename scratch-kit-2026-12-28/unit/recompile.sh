#!/usr/bin/env bash
# recompile.sh <classes> <root> <tests dir> <regex of test files>: only these of core's test files, over what was compiled
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
S=/tmp/claude-0/s/042001204567/scratchpad/s6; J=$S/bench/jdk/bin
$J/javac -nowarn -proc:none -Xmaxerrs 300 -cp "$3:$1:$(ls $S/unit/jars/*.jar $S/unit/lib/*.jar | tr '\n' ':')" -d $3 $(find $2/core/src/test/java -name '*.java' | grep -E "$4") 2>&1 | grep -A3 "error:" | cut -c1-220 | head -${5:-30}
