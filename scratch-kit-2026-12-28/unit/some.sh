#!/usr/bin/env bash
# some.sh <classes> <root> <tests dir> <regex of class names> [jvms] [seconds]: core's compiled tests, shared out to a few JVMs as each
# finishes one; says the failures, and the classes the time was not enough for
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
S=/tmp/claude-0/s/042001204567/scratchpad/s6; J=$S/bench/jdk/bin; c=$1; r=$2; o=$3; n=${5:-4}; s=${6:-100}
cp=$S/unit/each:$c:$(ls $S/unit/jars/*.jar $S/unit/lib/*.jar | tr '\n' ':'); d=$(mktemp -d $S/unit/done.XXXX)
cd $r/core; grep -rlE "@Test|@ParameterizedTest|@TestFactory|@RepeatedTest" $r/core/src/test/java | sed "s#.*/src/test/java/##; s#/#.#g; s#\.java\$##" | grep -E "$4" | sort > $d.names
for i in $(seq 1 $n); do timeout $s $J/java -Xss16m -Xmx${XMX:-2600m} -Duser.timezone=GMT -Dlegend.duckdb.library=$S/unit/duck/libduckdb_java.so_linux_amd64 -cp "$o:$cp:$r/core/src/main/resources:$r/core/src/main/edge:$r/core/src/test/resources:$S/unit/res" RunEach $d.names $d > $d.out.$i 2> $d.err.$i & done; wait
echo "classes $(wc -l < $d.names), run $(grep -lx done $d/* 2>/dev/null | wc -l), tests $(cat $d.out.* | awk '/^CLASS/{f+=$4; b+=$6} END{print f+0 ", failed " b+0}')"
cat $d.out.* | grep -v "^CLASS"; for f in $(cat $d.names); do [ "$(cat $d/$f 2>/dev/null)" = done ] || echo "NOT RUN $f"; done | head -${MISS:-20}
cat $d.out.* | awk '/^CLASS/ && $8>8000 {print "slow", $2, $8 " ms"}' | sort -k3 -rn | head -5; rm -rf $d $d.names $d.err.* $d.out.*
