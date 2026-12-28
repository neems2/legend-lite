#!/usr/bin/env bash
# assoc.sh <classes> <source root> <out folder>: the comparison's programs against one build; its answers of the probes alone
set -euo pipefail; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
S=/tmp/claude-0/s/042001204567/scratchpad/s6; here=/tmp/claude-0/s/042001204567/scratchpad/land/docs/records/mapping-compile-2026-12-25/scripts
. $S/agg/env.sh; jars=$(ls $S/time/jars/*.jar | tr '\n' ':'); o=$3; rm -rf $o; mkdir -p $o/programs $o/answers
"$J/javac" -nowarn -proc:none -cp "$1:$jars" -d $o/programs $(ls "$here"/*.java | grep -v "OneCheck\|EngineJson") 2>&1 | grep -v "^Note" | head -20 || true
"$J/java" -Xss256m -Xmx3g -Duser.timezone=GMT -cp "$1:$2/core/src/main/resources:$2/core/src/main/edge:$jars:$o/programs" com.legend.compiler.spec.Fingerprint $o/answers > $o/run.log 2>&1 || tail -5 $o/run.log
wc -l $o/answers/*.txt | tail -5
