#!/usr/bin/env bash
# run.sh <classes> <root> <tests dir> <regex of class names> [jvms]: core's compiled tests in a few JVMs; failures at the end
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
S=/tmp/claude-0/s/042001204567/scratchpad/s6; J=$S/bench/jdk/bin; c=$1; r=$2; o=$3; n=${5:-4}
cp=$c:$(ls $S/unit/jars/*.jar $S/unit/lib/*.jar | tr '\n' ':')
cd $r/core; grep -rlE "@Test|@ParameterizedTest|@TestFactory|@RepeatedTest" $r/core/src/test/java | grep -vE "Kerberos|SnowflakeExchange|TicketToSnowflake|BoundaryRequest|LiteApiConformance|DuckDbOutputPlan|JacksonRoundTrip|BoundaryLiteExports|HostOperationsTakeNoSql|QueryDoorTest|SnapCopy" | sed "s|$r/core/src/test/java/||; s|/|.|g; s|\.java$||" | grep -E "$4" | sort > $o.names
rm -f $o.run.*; for i in $(seq 1 $n); do awk -v n=$n -v i=$i 'NR%n==i-1' $o.names > $o.part.$i; ( [ -s $o.part.$i ] && timeout 1500 $J/java -Xss16m -Xmx2600m -Duser.timezone=GMT -Dlegend.duckdb.library=$S/unit/duck/libduckdb_java.so_linux_amd64 -cp "$o:$cp:$r/core/src/main/resources:$r/core/src/main/edge:$r/core/src/test/resources:$S/unit/res" RunTest $(cat $o.part.$i) > $o.run.$i 2> $o.err.$i ) & done; wait
grep -h "^tests" $o.run.*
