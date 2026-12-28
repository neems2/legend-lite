#!/usr/bin/env bash
# run.sh <json|lite> <projects|trading> <cores> <warm> <rounds> <variant...>: the variants taking turns in one JVM
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
S0=/tmp/claude-0/s/042001204567/scratchpad; S=$S0/s6; B=$S/bench; O=$S/skip; jars=$(ls $S/time/jars/*.jar | tr '\n' ':')
door=$1; f=$B/$2.json; [ $1 = lite ] && { f=$B/$2.pure; [ $2 = projects ] && f=$S0/big/model.pure; }; name=$2; cores=$3; warm=$4; n=$5; shift 5
a=(); for v in "$@"; do a+=("$v=$O/flags/$v:$O/ask:$O/classes:$O/src/core/src/main/resources:$O/src/core/src/main/edge:$jars"); done
echo "== $door $name"; taskset -c $cores $B/jdk/bin/java -Xmx5g -Xss16m -XX:ReservedCodeCacheSize=900m -Duser.timezone=GMT -cp "$B/many/classes:$O/classes" Many $door $f $warm $n "${a[@]}" 2>&1 | tail -20
