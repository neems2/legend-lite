#!/usr/bin/env bash
# times main, pull request 633's head and the working tree on the JVM, interleaved
set -euo pipefail
cd /home/user/legend-lite
export PATH=/root/.local/bin:$PATH
S=/tmp/claude-0/s/042001204567/scratchpad; W=$S/s6/time; H=$S/hand/work
here="$PWD/docs/records/mapping-compile-2026-12-25/scripts"
runfiles="$PWD/bazel-bin/core/product_sql_measure.runfiles"
java="$(ls -d "$runfiles"/*remotejdk*/bin | head -1)"
jars="$(find -L "$runfiles" -name '*.jar' ! -path '*remotejdk*' | sort | tr '\n' ':')"
# the runfiles are links into Bazel's output: the jars are read from a copy, so a build beside this changes nothing
mkdir -p $W/jars; if [ ! -f $W/jars/done ]; then i=0; IFS=:; for j in $jars; do [ -n "$j" ] && cp -fL "$j" $W/jars/$((i++)).jar; done; unset IFS; touch $W/jars/done; fi
cp=$(ls $W/jars/*.jar | tr '\n' ':')
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
side() { # name commit
  local o=$W/$1; [ -f $o/ok ] && return 0
  rm -rf $o; mkdir -p $o/src $o/classes $o/programs
  git archive "$2" core/src/main | tar -x -C $o/src
  find $o/src/core/src/main/java -name '*.java' > $o/sources
  "$java/javac" -nowarn -proc:none -J-Xmx2g -cp "$cp" -d $o/classes @$o/sources > $o/log 2>&1
  "$java/javac" -nowarn -proc:none -cp "$o/classes:$cp" -d $o/programs $here/Timed.java >> $o/log 2>&1
  touch $o/ok
}
run() { local o=$W/$1; shift; "$java/java" -Xss256m -Xmx5g -Duser.timezone=GMT -cp "$o/classes:$o/src/core/src/main/resources:$o/src/core/src/main/edge:$cp:$o/programs" com.legend.compiler.spec.Timed "$@"; }
for v in "$@"; do side ${v%%=*} ${v##*=}; done
for round in 1 2 3; do for door in engine lite; do for model in trading projects; do
  order="$*"; [ $((round % 2)) = 0 ] && order="$(printf '%s\n' "$@" | tac | tr '\n' ' ')"
  for v in $order; do echo "$round $door $model ${v%%=*} $(run ${v%%=*} $H/$model.pure $door 120)"; done
done; done; done
echo finished
