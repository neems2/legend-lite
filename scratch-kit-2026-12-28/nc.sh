#!/usr/bin/env bash
# compiles a tree's product as Bazel does, with Error Prone's defaults and NullAway: nc.sh <root> <out> <lines>
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
S=/tmp/claude-0/s/042001204567/scratchpad/s6
R=${1:-/home/user/legend-lite}; O=${2:-$S/nc}
J=/home/user/legend-lite/bazel-bin/core/product_sql_measure.runfiles/rules_java++toolchains+remotejdk25_linux/bin
E=/root/.cache/bazel/_bazel_root/e8817d619d2dbe75028d8b0114f08e2c
M=$E/execroot/_main/bazel-out/k8-fastbuild/bin/external/rules_jvm_external++maven+maven_tools
P=$E/external/rules_java++toolchains+remote_java_tools/java_tools/JavaBuilder_deploy.jar:$M/com/uber/nullaway/nullaway/0.13.8/nullaway-0.13.8.jar:$M/org/checkerframework/dataflow-nullaway/4.0.0/dataflow-nullaway-4.0.0.jar
jars=$(ls $S/time/jars/*.jar | tr '\n' ':')
rm -rf $O/classes; mkdir -p $O/classes
cd $R && find core/src/main/java json/src/main/java -name '*.java' > $O/sources.now
X=""; for p in api file main model parser processing tree util code comp; do X="$X -J--add-exports=jdk.compiler/com.sun.tools.javac.$p=ALL-UNNAMED -J--add-opens=jdk.compiler/com.sun.tools.javac.$p=ALL-UNNAMED"; done
opts=$(python3 - "$R" <<'PY'
import re,sys
r=sys.argv[1]; o=[]
for f in ('tools/nullaway/defs.bzl','tools/java/defs.bzl'):
    o+=re.findall(r'"(-Xep[^"]+)"',open(r+'/'+f).read())
print(' '.join(o))
PY
)
$J/javac $X -nowarn -Xmaxerrs 200 -XDcompilePolicy=simple -XDaddTypeAnnotationsToSymbol=true --should-stop=ifError=FLOW -processorpath $P "-Xplugin:ErrorProne -XepAllErrorsAsWarnings $opts" -proc:none -cp "$jars" -d $O/classes @$O/sources.now > $O/log 2>&1
grep -c "\[NullAway\]" $O/log; grep -E "\[NullAway\]|error:|StringCaseLocale|DefaultLocale" -A2 $O/log | head -${3:-30}
