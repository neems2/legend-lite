#!/usr/bin/env bash
# run.sh <classes dir> <source root> [width] [probe]
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
S=/tmp/claude-0/s/042001204567/scratchpad/s6; J=$S/bench/jdk/bin
jars=$(ls $S/time/jars/*.jar | tr '\n' ':')
o=$(mktemp -d $S/gaps/c.XXXX)
$J/javac -nowarn -proc:none -cp "$1:$jars" -d $o $S/gaps/${4:-Gaps}.java 2>&1 | grep -v "^Note" | head -20
$J/java -Xmx1500m -cp "$o:$1:$2/core/src/main/resources:$jars" ${4:-Gaps} ${3:-230} 2>&1
rm -rf $o
