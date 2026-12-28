#!/usr/bin/env bash
# nc1.sh <root> <classes> <files under the root...>: compiles only these files against a build's classes, with NullAway, into <classes>
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
S=/tmp/claude-0/s/042001204567/scratchpad/s6; R=$1; C=$2; shift 2
J=$S/bench/jdk/bin; E=/root/.cache/bazel/_bazel_root/e8817d619d2dbe75028d8b0114f08e2c
M=$E/execroot/_main/bazel-out/k8-fastbuild/bin/external/rules_jvm_external++maven+maven_tools
P=$E/external/rules_java++toolchains+remote_java_tools/java_tools/JavaBuilder_deploy.jar:$M/com/uber/nullaway/nullaway/0.13.8/nullaway-0.13.8.jar:$M/org/checkerframework/dataflow-nullaway/4.0.0/dataflow-nullaway-4.0.0.jar
X=""; for p in api file main model parser processing tree util code comp; do X="$X -J--add-exports=jdk.compiler/com.sun.tools.javac.$p=ALL-UNNAMED -J--add-opens=jdk.compiler/com.sun.tools.javac.$p=ALL-UNNAMED"; done
opts=$(cd $R && python3 -c "import re;print(' '.join(sum((re.findall(r'\"(-Xep[^\"]+)\"',open(f).read()) for f in ('tools/nullaway/defs.bzl','tools/java/defs.bzl')),[])))")
cd $R && $J/javac $X -nowarn -XDcompilePolicy=simple -XDaddTypeAnnotationsToSymbol=true --should-stop=ifError=FLOW -processorpath $P "-Xplugin:ErrorProne -XepAllErrorsAsWarnings $opts" -proc:none -cp "$C:$(ls $S/time/jars/*.jar | tr '\n' ':')" -d $C "$@" 2>&1 | grep -v "^Note\|^WARNING"
echo "compiled $# file(s)"
