#!/usr/bin/env bash
# tree.sh <classes> <source root> <out folder> <model> <function>...
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
S=/tmp/claude-0/s/042001204567/scratchpad/s6; L=${SCRIPTS:-$S/scripts1}; J=$S/bench/jdk/bin
jars=$(ls $S/time/jars/*.jar | tr '\n' ':'); c=$1; r=$2; o=$3; m=$4; shift 4
rm -rf $o; mkdir -p $o/programs
$J/javac -nowarn -proc:none -cp "$c:$jars" -d $o/programs $S/tree/OneTree.java $(ls $L/*.java | grep -v "OneCheck\|EngineJson\|RandomAnswers\|Work.java") 2>&1 | grep -v "^Note" | head
$J/java -Xss256m -Xmx2500m -cp "$c:$r/core/src/main/resources:$r/core/src/main/edge:$jars:$o/programs" com.legend.compiler.spec.OneTree $m $o "$@"
rm -rf $o/programs
