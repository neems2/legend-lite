#!/usr/bin/env bash
# full.sh <classes> <source root> <out>: the whole fingerprint of both large models
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
S0=/tmp/claude-0/s/042001204567/scratchpad; S=$S0/s6; . $S/agg/env.sh; jars=$(ls $S/time/jars/*.jar | tr '\n' ':'); L=${SCRIPTS:-$S0/land/docs/records/mapping-compile-2026-12-25/scripts}
rm -rf $3; mkdir -p $3/programs $3/answers
"$J/javac" -nowarn -proc:none -cp "$1:$jars" -d $3/programs $(ls "$L"/*.java | grep -v "OneCheck\|EngineJson\|RandomAnswers") 2>&1 | grep -v "^Note" | head
"$J/java" -XX:+UseSerialGC -Xss256m -Xmx3500m -Duser.timezone=GMT -cp "$1:$2/core/src/main/resources:$2/core/src/main/edge:$jars:$3/programs" com.legend.compiler.spec.Fingerprint $3/answers $S0/hand/work/projects.pure $S0/hand/work/trading.pure > $3/log 2>&1; echo "$3 exit $? $(cat $3/answers/*.txt | wc -l) lines"
