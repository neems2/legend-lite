#!/bin/bash
# jt.sh <filter> : the history tests from the sources, with no bazel. NOCOMPILE=1 to reuse the classes; T= another test target
S=/tmp/claude-0/s/873238964811/scratchpad
cd /home/user/ll2; RF=$PWD/bazel-bin/core/history_loads_test.runfiles
J=$(ls -d /root/.cache/bazel/_bazel_root/*/external/*remotejdk25_linux/bin | head -1)
if [ -z "$NOCOMPILE" ]; then
  bash $S/jc.sh; mkdir -p $S/jt
  CP=$S/jc:$(find -L $RF -name "*.jar" | grep -v 'history_loads_test.jar$' | tr '\n' ':')$RF/_main/core/history_loads_test.jar
  $J/javac -nowarn -proc:none -d $S/jt -cp "$CP" core/src/test/java/com/legend/exec/History{Loads,LoadsDuckDbTest,LoadsPostgresTest,Snapshots,Incrementals,Views,BusinessDates,Dates,MadeUp}.java core/src/test/java/com/legend/exec/RaisedKindTest.java core/src/test/java/com/legend/executionplan/Csv{Parts,AsWritten}Test.java 2>&1 | grep -A2 "error:" | head -30
fi
cd $RF/_main; export JAVA_RUNFILES=$RF RUNFILES_DIR=$RF TEST_SRCDIR=$RF TEST_TMPDIR=$S/jttmp TEST_WORKSPACE=_main TESTBRIDGE_TEST_ONLY="$1"
/home/user/ll2/bazel-bin/core/${T:-history_loads_test} --main_advice_classpath=$S/jc:$S/jt --select-class=${C:-com.legend.exec.HistoryLoadsDuckDbTest} "${@:2}" > $S/jt.log 2>&1
grep -E "=>|tests successful|tests failed|History[A-Za-z]*\.java:|rror: " $S/jt.log | cut -c1-600 | head -60
