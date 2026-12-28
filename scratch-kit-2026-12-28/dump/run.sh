#!/usr/bin/env bash
# run.sh <classes> <out dir> <root>: the typed code of every generated function of the stress corpus, one a line
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
S=/tmp/claude-0/s/042001204567/scratchpad/s6; J=$S/bench/jdk/bin; c=$1; o=$2; r=$3
cp=$c:$(ls $S/unit/jars/*.jar $S/unit/lib/*.jar | tr '\n' ':'); rm -rf $o/classes; mkdir -p $o/classes
$J/javac -nowarn -proc:none -cp "$cp" -d $o/classes $S/dump/src/com/legend/testing/TypedCode.java $S/dump/src/com/legend/integration/Dump.java -sourcepath $r/core/src/test/java $r/core/src/test/java/com/legend/integration/StressCorpus.java 2>&1 | head -20
cd $r/core; $J/java -Xss16m -Xmx3g -Duser.timezone=GMT -cp "$o/classes:$cp:$r/core/src/main/resources:$r/core/src/main/edge:$S/unit/res" com.legend.integration.Dump $o/code.tsv; wc -l $o/code.tsv
