#!/usr/bin/env bash
# judge.sh <classes> <model...>: what a compile refuses in each edition
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
S=/tmp/claude-0/s/042001204567/scratchpad/s6; J=$S/bench/jdk/bin; r=/tmp/claude-0/s/042001204567/scratchpad/wt/ops; c=$1; shift
cp=$c:$(ls $S/time/jars/*.jar | tr '\n' ':'); o=$S/mj/j/out; mkdir -p $o
[ $o/Judge.class -nt $S/mj/j/Judge.java ] || $J/javac -nowarn -proc:none -cp "$cp" -d $o $S/mj/j/Judge.java 2>&1 | grep -v "^Note"
$J/java -Xss16m -XX:TieredStopAtLevel=1 -cp "$o:$cp:$r/core/src/main/resources:$r/core/src/main/edge" Judge "$@" 2>&1
