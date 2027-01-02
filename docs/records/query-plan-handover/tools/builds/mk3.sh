#!/bin/bash
# mk3.sh <name> <tree>: compile <tree>'s lowering into $S/t1/<name>
S=/tmp/claude-0/s/729287805208/scratchpad; J=/root/.cache/bazel/_bazel_root/878f58c00dceca930022a550d9710593/external/rules_java++toolchains+remotejdk25_linux/bin
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
n=$1; cd $S/t1; rm -rf ${n}src $n; mkdir -p ${n}src $n
cp -r $2/core/src/main/java/com/legend/lowering ${n}src/
$J/javac -nowarn -proc:none -d $n -cp "$(paste -sd: $S/cp/now.list)" $(find ${n}src -name "*.java") 2>&1 | grep -v "^Note:" | head -8
