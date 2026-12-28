#!/usr/bin/env bash
# pairj.sh <A> <B> <model> <lite|json> <launches> <pairs>: PairCheck over several JVMs, then pairstat
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
S=/tmp/claude-0/s/042001204567/scratchpad/s6; B=$S/bench; jars=$(ls $S/time/jars/*.jar | tr '\n' ':'); cp() { O=$B/jvm/$1; echo "$O/classes/:$O/src/core/src/main/resources/:$O/src/core/src/main/edge/:$jars"; }
o=$B/pairj-$(basename $3 | tr '.' '-')-$4-$1-$2.txt; : > $o
for l in $(seq 1 $5); do $B/jdk/bin/java -Xmx6g -Xss16m -Duser.timezone=GMT -cp $B/pj/out PairCheck "$(cp $1)" "$(cp $2)" $4 $3 25 $6 $((l*31)) $([ $((l%2)) = 0 ] && echo swap) >> $o 2>&1; done; echo "$1 -> $2 $(basename $3) $4 JVM $(python3 $B/pairstat.py $o) $(grep -o '| [a-z]*$' $o | sort | uniq -c | tr -d '\n')"
