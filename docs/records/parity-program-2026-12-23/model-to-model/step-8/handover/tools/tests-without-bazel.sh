#!/bin/bash
S=/tmp/claude-0/s/727355092056/scratchpad
cd $S/own/suite/sweep
D=/root/.cache/bazel/_bazel_root/f010f2854e4ba2b775716964eae0c6eb/execroot/_main/bazel-out/k8-fastbuild/bin/duckdb/libduckdb_java.so_linux_amd64
J="$(cat jdk.txt)/java"
CP="tcls789m:nodbx:res789:$S/ask-lite/${B:-j789n}:$(cat jars.txt)"
run() { # name lane class
  env -u JAVA_TOOL_OPTIONS "$J" -Xmx1200m -Duser.timezone=GMT -Dfile.encoding=UTF-8 --enable-native-access=ALL-UNNAMED -Dlegend.duckdb.library=$D ${2:+-Dlegend.test.lane=$2} -cp "$CP" RunTests $3 > run789n/$1.out 2>&1
  echo "$1: $(grep -a -i "tests\? \(found\|successful\|failed\)\|passed\|failed" run789n/$1.out | tail -4 | tr '\n' ' ')"
}
run uc.duck "" com.legend.integration.UseCasesTest &
run wa.duck "" com.legend.integration.WorkedAnswersTest &
wait
run uc.h2 h2 com.legend.integration.UseCasesTest &
run wa.h2 h2 com.legend.integration.WorkedAnswersTest &
wait
run uc.sqlite sqlite com.legend.integration.UseCasesTest &
run wa.sqlite sqlite com.legend.integration.WorkedAnswersTest &
wait
run plans "" com.legend.planner.UseCasesOnEveryDatabaseTest
