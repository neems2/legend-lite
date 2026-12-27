#!/usr/bin/env bash
# run.sh <classes> <models> <out> [parts]: one build's answers of a file of models, in parts run at once
set -euo pipefail; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
S=/tmp/claude-0/s/042001204567/scratchpad/s6; L=${SCRIPTS:-/tmp/claude-0/s/042001204567/scratchpad/land/docs/records/mapping-compile-2026-12-25/scripts}
. $S/agg/env.sh; jars=$(ls $S/time/jars/*.jar | tr '\n' ':'); n=${4:-1}; p=$3.programs; rm -rf $p; mkdir -p $p
"$J/javac" -nowarn -proc:none -cp "$1:$jars" -d $p $S/fuzz/src/com/legend/compiler/spec/Fuzz.java $(ls "$L"/*.java | grep -v "OneCheck\|EngineJson") 2>&1 | grep -v "^Note" | head -20 || true
for i in $(seq 0 $((n-1))); do
"$J/java" -XX:+UseSerialGC -Xss16m -Xmx1500m -Duser.timezone=GMT -cp "$1:/home/user/legend-lite/core/src/main/resources:/home/user/legend-lite/core/src/main/edge:$jars:$p" com.legend.compiler.spec.Fuzz $2 $3.$i $i $n > $3.$i.log 2>&1 &
done; wait; cat $(for i in $(seq 0 $((n-1))); do echo $3.$i; done) > $3; rm -f $3.[0-9]
