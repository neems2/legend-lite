#!/usr/bin/env bash
# compiles the main tree's product into c601/classes
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
S=/tmp/claude-0/s/042001204567/scratchpad/s6
R=${1:-/home/user/legend-lite}; O=${2:-$S/c601}
J=/home/user/legend-lite/bazel-bin/core/product_sql_measure.runfiles/rules_java++toolchains+remotejdk25_linux/bin
jars=$(ls $S/time/jars/*.jar | tr '\n' ':')
rm -rf $O/classes; mkdir -p $O/classes
cd $R && find core/src/main/java json/src/main/java duckdb/src/main/java -name '*.java' > $O/sources.now
head -c 0 /dev/null
$J/javac -nowarn -proc:none -Xmaxerrs 200 -cp "$jars" -d $O/classes @$O/sources.now 2>&1 | grep -v "^Note" | head -${3:-80}
