#!/usr/bin/env bash
# clk.sh <tree> [name]: the tree's sources copied, the clock put in, compiled into clk/<name>/classes
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
S=/tmp/claude-0/s/042001204567/scratchpad/s6; J=$S/bench/jdk/bin; o=$S/clk/${2:-now}; rm -rf $o; mkdir -p $o/src $o/classes; cd $1
tar -c json/src/main/java core/src/main/java core/src/main/resources core/src/main/edge wasm/src/main/java/planner/Boundary.java wasm/src/main/java/planner/HostOperationsJson.java wasm/src/edge/java/com/legend/edge/wasm/EdgeBoundary.java | tar -x -C $o/src
python3 $S/clk/instr.py $o/src || exit 1
jars=$(ls $S/time/jars/*.jar | tr '\n' ':')
(cd $o/src && find . -name '*.java' > ../sources && $J/javac -nowarn -proc:none -Xmaxerrs 50 -cp "$jars" -d ../classes @../sources 2>&1 | grep -v "^Note" | head -20)
$J/javac -nowarn -proc:none -cp "$o/classes:$jars" -d $o/classes $S/bench/OneCheck.java $S/clk/ClkCheck.java 2>&1 | head -5; echo "classes $(find $o/classes -name '*.class' | wc -l)"
