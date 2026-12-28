#!/usr/bin/env bash
# arch.sh <classes> <root> <tests dir> <out>: ArchitectureTest by hand, the product's classes as one jar
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
S=/tmp/claude-0/s/042001204567/scratchpad/s6; J=$S/bench/jdk/bin; c=$1; r=$2; t=$3; o=$4; mkdir -p $o
$J/jar --create --no-compress --file $o/product.jar -C $c . ; echo $o/product.jar > $o/list.txt
cp=$c:$(ls $S/unit/jars/*.jar $S/unit/lib/*.jar | tr '\n' ':'); p=""
for k in product edge core authored build_time build.time core_only; do p="$p -Dlegend.$k.jars=$o/list.txt"; done
cd $r/core; $J/java -Xss16m -Xmx3g $p -cp "$t:$cp:$r/core/src/main/resources:$S/unit/res" RunTest com.legend.ArchitectureTest > $o/run.txt 2>&1; grep "^tests" $o/run.txt
