#!/usr/bin/env bash
# run.sh <classes> <source root> <models> <out> [parts]
set -euo pipefail; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
S=/tmp/claude-0/s/042001204567/scratchpad/s6; J=$S/bench/jdk/bin
jars=$(ls $S/time/jars/*.jar | tr '\n' ':'); n=${5:-3}; p=$4.programs; rm -rf $p; mkdir -p $p
$J/javac -nowarn -proc:none -cp "$1:$jars" -d $p $S/fuzz/gap/RandomGaps.java 2>&1 | grep -v "^Note" | head -20 || true
for i in $(seq 0 $((n-1))); do
$J/java -XX:+UseSerialGC -Xmx1500m --enable-native-access=ALL-UNNAMED -Duser.timezone=GMT -cp "$p:$S/fuzz/gap/lib:$S/fuzz/gap/lib/duckdb_jdbc-2.0.1.0.jar:$1:$2/core/src/main/resources:$2/core/src/main/edge:$jars" RandomGaps $3 $4.$i $i $n > $4.$i.log 2>&1 &
done; wait; cat $(for i in $(seq 0 $((n-1))); do echo $4.$i; done) > $4; cat $4.*.log | head -5; rm -rf $4.[0-9] $4.*.log $p
cut -f2 $4 | sort | uniq -c | sort -rn
