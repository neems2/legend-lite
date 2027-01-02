#!/bin/bash
# swap.sh <classes dir under t1> <model.pure> <queries.tsv> [true = print SQL]; SWAP=held|deployed swaps T_PERSON's read; BOTH=1 compares the roads
S=/tmp/claude-0/s/729287805208/scratchpad; J=/root/.cache/bazel/_bazel_root/878f58c00dceca930022a550d9710593/external/rules_java++toolchains+remotejdk25_linux/bin
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
$J/java --enable-native-access=ALL-UNNAMED -Xmx1g -Xss64m -XX:TieredStopAtLevel=1 -Dlegend.trial.debug=true -Dprobe.full=true -Dprobe.sql=${4:-false} -Dprobe.swap=${SWAP:-} ${BOTH:+-Dlegend.plan.bothroads=true} -cp "$S/t1/$1:$S/t18/cls:$(paste -sd: $S/cp/now.list)" com.legend.lowering.SwapProbe $2 $3 2>&1 | grep -a -v "^[[:space:]]*at "
