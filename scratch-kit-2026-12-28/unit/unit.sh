#!/usr/bin/env bash
# unit.sh <classes> <root> <test class fqn...>: core's unit tests by hand, against one build
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
S=/tmp/claude-0/s/042001204567/scratchpad/s6; J=$S/bench/jdk/bin; c=$1; r=$2; shift 2
cp=$c:$(ls $S/unit/jars/*.jar $S/unit/lib/*.jar | tr '\n' ':'); o=$(mktemp -d $S/unit/out.XXXX)
$J/javac -nowarn -proc:none -cp "$cp" -sourcepath $r/core/src/test/java -d $o $S/unit/RunTest.java $(for t in "$@"; do echo $r/core/src/test/java/$(echo $t | tr . /).java; done) 2>&1 | grep -v "^Note" | head -20
$J/java -Xss16m -Xmx1500m -Duser.timezone=GMT -cp "$o:$cp:$r/core/src/main/resources:$r/core/src/main/edge:$r/core/src/test/resources:$S/unit/res" RunTest "$@" 2>&1
rm -rf $o
