#!/usr/bin/env bash
# jvmbuild.sh <name> <commit>: a commit's compiler and both doors, compiled into bench/jvm/<name>
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
S=/tmp/claude-0/s/042001204567/scratchpad/s6; B=$S/bench; O=$B/jvm/$1; J=$B/jdk/bin
rm -rf $O; mkdir -p $O/src $O/classes; cd /home/user/legend-lite
git archive $2 json/src/main/java core/src/main/java core/src/main/resources core/src/main/edge wasm/src/main/java/planner/Boundary.java wasm/src/main/java/planner/HostOperationsJson.java wasm/src/edge/java/com/legend/edge/wasm/EdgeBoundary.java | tar -x -C $O/src
jars=$(ls $S/time/jars/*.jar | tr '\n' ':')
(cd $O/src && find . -name '*.java' > ../sources && $J/javac -nowarn -proc:none -Xmaxerrs 50 -cp "$jars" -d ../classes @../sources 2>&1 | grep -v "^Note" | head -20)
$J/javac -nowarn -proc:none -cp "$O/classes:$jars" -d $O/classes $B/OneCheck.java 2>&1 | head -5
echo "$1 $2 classes $(find $O/classes -name '*.class' | wc -l)"
