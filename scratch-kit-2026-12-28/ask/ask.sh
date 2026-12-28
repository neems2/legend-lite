#!/usr/bin/env bash
# ask.sh <classes> <frames> <runtime> <model.pure> <query...>
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
S=/tmp/claude-0/s/042001204567/scratchpad/s6; J=$S/bench/jdk/bin; r=/tmp/claude-0/s/042001204567/scratchpad/wt/ops; c=$1; shift
cp=$c:$(ls $S/time/jars/*.jar | tr '\n' ':'); o=$S/ask/out-$(basename $(dirname $c)); mkdir -p $o
[ $o/Ask.class -nt $S/ask/Ask.java ] || $J/javac -nowarn -proc:none -cp "$cp" -d $o $S/ask/Ask.java 2>&1 | grep -v "^Note"
$J/java -Xss16m -XX:TieredStopAtLevel=1 -cp "$o:$cp:$r/core/src/main/resources:$r/core/src/main/edge" Ask "$@" 2>&1
