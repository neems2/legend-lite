#!/usr/bin/env bash
# answers.sh <commit>...: every answer the comparison asks for, of each commit's compiler, kept by commit under s6/ans
set -euo pipefail
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
S=/tmp/claude-0/s/042001204567/scratchpad/s6; R=/home/user/legend-lite
here=/tmp/claude-0/s/042001204567/scratchpad/land/docs/records/mapping-compile-2026-12-25/scripts
. $S/agg/env.sh
jars=$(ls $S/time/jars/*.jar | tr '\n' ':')
for c in "$@"; do
  sha=$(git -C $R rev-parse --short=10 "$c"); o=$S/ans/$sha
  if [ -f "$o/done" ]; then echo "$c $sha kept"; continue; fi
  rm -rf "$o"; mkdir -p "$o/src" "$o/classes" "$o/programs" "$o/answers"
  git -C $R archive "$sha" core/src/main | tar -x -C "$o/src"
  find "$o/src/core/src/main/java" -name '*.java' > "$o/sources"
  "$J/javac" -nowarn -proc:none -J-Xmx2g -cp "$jars" -d "$o/classes" @"$o/sources" > "$o/javac.log" 2>&1 || { grep -v '^Note' "$o/javac.log" | head; exit 1; }
  "$J/javac" -nowarn -proc:none -cp "$o/classes:$jars" -d "$o/programs" $(ls "$here"/*.java | grep -v "OneCheck\|EngineJson") > "$o/javac2.log" 2>&1 || { head "$o/javac2.log"; exit 1; }
  "$J/java" -Xss256m -Xmx4500m -Duser.timezone=GMT -cp "$o/classes:$o/src/core/src/main/resources:$o/src/core/src/main/edge:$jars:$o/programs" \
    com.legend.compiler.spec.Fingerprint "$o/answers" $S/../hand/work/projects.pure $S/../hand/work/trading.pure > "$o/run.log" 2>&1 || { tail -5 "$o/run.log"; exit 1; }
  rm -rf "$o/classes" "$o/src"; touch "$o/done"; echo "$c $sha answered"
done
