#!/bin/bash
# build.sh <worktree folder> <build name>: the worktree's core compiled into $S/ask-lite/<name>, with its Ask
set -e
S=/tmp/claude-0/s/727355092056/scratchpad; wt=$S/$1; out=$S/ask-lite/$2
run=/home/user/legend-lite/bazel-bin/core/core_tests_integration.runfiles
jdk=$(dirname "$(readlink -f "$(find "$run"/rules_java++toolchains+remotejdk*/bin/java | head -1)")")
jars=$(find -L "$run" -name '*.jar' | sort | tr '\n' ':')
[ -e "$out" ] && { echo "$out is there already"; exit 1; }
mkdir -p "$out"
find "$wt/core/src/main/java" -name '*.java' | grep -v 'platform/\(ImplementationTable\|DeclarationTable\).java' > "$out.files"
env -u JAVA_TOOL_OPTIONS "$jdk/javac" -J-Xmx1400m -proc:none -nowarn -implicit:none -d "$out" -cp "$jars" "@$out.files" \
  "$wt/docs/records/parity-program-2026-12-23/model-to-model/ask/Ask.java"
cp -r "$wt/core/src/main/resources/." "$out/"; echo "built $out"
