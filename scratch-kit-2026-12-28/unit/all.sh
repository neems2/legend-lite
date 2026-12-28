#!/usr/bin/env bash
# all.sh <classes> <root> <out>: core's whole test tree compiled against one build; errors by file
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
S=/tmp/claude-0/s/042001204567/scratchpad/s6; J=$S/bench/jdk/bin; c=$1; r=$2; o=$3
cp=$c:$(ls $S/unit/jars/*.jar $S/unit/lib/*.jar | tr '\n' ':')
rm -rf $o; mkdir -p $o; find $r/core/src/test/java -name '*.java' | grep -v "Kerberos[A-Za-z]*Test\|SnowflakeExchange\|TicketToSnowflake\|BoundaryRequest\|LiteApiConformance\|DuckDbOutputPlan\|JacksonRoundTrip\|BoundaryLiteExports\|HostOperationsTakeNoSql\|QueryDoorTest\|SnapCopy" > $o.files
$J/javac -nowarn -proc:none -Xmaxerrs 3000 -cp "$cp" -d $o @$o.files $S/unit/RunTest.java > $o.log 2>&1
grep "error:" $o.log | sed "s|$r/core/src/test/java/com/legend/||" | cut -d: -f1 | sort | uniq -c | sort -rn | head -${4:-40}
tail -1 $o.log
