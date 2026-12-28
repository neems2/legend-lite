#!/usr/bin/env bash
# turns.sh <A> <B> <out> <json|lite> <projects|trading> <launches> [cores]: two builds taking turns in one JVM, launch by launch (A and B change places every launch)
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
S0=/tmp/claude-0/s/042001204567/scratchpad; S=$S0/s6; B=$S/bench; jars=$(ls $S/time/jars/*.jar | tr '\n' ':'); f=$B/$5.json; [ $4 = lite ] && { f=$B/$5.pure; [ $5 = projects ] && f=$S0/big/model.pure; }
cp(){ echo "$B/turns/ask-$1:$B/jvm/$1/classes:$B/jvm/$1/src/core/src/main/resources:$B/jvm/$1/src/core/src/main/edge:$jars"; }
for b in $1 $2; do [ -d $B/turns/ask-$b ] || { mkdir -p $B/turns/ask-$b; $B/jdk/bin/javac -nowarn -proc:none -cp "$B/jvm/$b/classes:$jars" -d $B/turns/ask-$b $B/turns/Ask.java; }; done
[ -d $B/turns/main2 ] || { mkdir -p $B/turns/main2; $B/jdk/bin/javac -nowarn -proc:none -d $B/turns/main2 $B/turns/Turns.java; }
for r in $(seq 1 $6); do a=$1; b=$2; s=+; [ $((r % 2)) = 0 ] && { a=$2; b=$1; s=-; }
  echo "$4 $5 $s $(taskset -c ${7:-0,1} $B/jdk/bin/java -Xmx5g -Xss16m -Duser.timezone=GMT -cp "$B/turns/main2:$B/jvm/$1/classes" Turns $4 $f 60 100 "$(cp $a)" "$(cp $b)" 2>&1 | tail -1)" >> $3; done
