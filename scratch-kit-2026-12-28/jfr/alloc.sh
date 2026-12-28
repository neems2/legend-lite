#!/usr/bin/env bash
# alloc.sh <jvm build> <lite|json> <projects|trading>: bytes allocated by one check
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
S0=/tmp/claude-0/s/042001204567/scratchpad; S=$S0/s6; B=$S/bench; jars=$(ls $S/time/jars/*.jar | tr '\n' ':'); c=$1
f=$B/$3.json; [ $2 = lite ] && { f=$B/$3.pure; [ $3 = projects ] && f=$S0/big/model.pure; }
o=$S/jfr/al-$(basename $c); mkdir -p $o; $B/jdk/bin/javac -nowarn -proc:none -cp "$c/classes:$jars" -d $o $S/jfr/Alloc.java
taskset -c ${4:-0,1} $B/jdk/bin/java -Xmx4g -Xss16m -Duser.timezone=GMT -cp "$o:$c/classes:$c/src/core/src/main/resources:$c/src/core/src/main/edge:$jars" Alloc $2 $f 12 6 2>&1
