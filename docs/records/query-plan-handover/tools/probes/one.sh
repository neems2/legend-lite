#!/bin/bash
# one.sh <classes dir name under t1> <model.pure> <queries.tsv> [sql] : the why-probe over one file
S=/tmp/claude-0/s/729287805208/scratchpad; J=/root/.cache/bazel/_bazel_root/878f58c00dceca930022a550d9710593/external/rules_java++toolchains+remotejdk25_linux/bin
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
$J/java --enable-native-access=ALL-UNNAMED -Xmx1g -Xss64m -XX:TieredStopAtLevel=1 -Dlegend.trial.debug=true -Dprobe.sql=${4:-false} ${BOTH:+-Dlegend.plan.bothroads=true} -cp "$S/t1/$1:$S/t17/cls:$(paste -sd: $S/cp/now.list)" com.legend.planner.WhyProbe $2 $3 2>&1 | grep -a "^Q\|^ROAD\|^ERR\|^TREE\|^SQL\|Exception in"
