#!/usr/bin/env bash
# run.sh <classes>: the probe against one build
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
S=/tmp/claude-0/s/042001204567/scratchpad/s6; J=$S/bench/jdk/bin; r=/tmp/claude-0/s/042001204567/scratchpad/wt/ops
cp=$1:$(ls $S/time/jars/*.jar | tr '\n' ':'); o=$(mktemp -d $S/probe741/out.XXXX)
$J/javac -nowarn -proc:none -cp "$cp" -d $o $S/probe741/P.java 2>&1 | grep -v "^Note"
$J/java -Xss16m -cp "$o:$cp:$r/core/src/main/resources:$r/core/src/main/edge" P 2>&1; rm -rf $o
