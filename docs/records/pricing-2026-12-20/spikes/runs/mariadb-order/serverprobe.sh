#!/bin/bash
# serverprobe.sh <ClickHouse|MySQL|MariaDB|Trino> <probe file> [budget]: plan and run given queries, the rule off and on
P=/tmp/claude-0/s/192911261376/scratchpad/probe; l=$(echo $1 | tr 'A-Z' 'a-z')
D=/var/tmp/pgwrap/sp_$1; mkdir -p $D; cd $D
env HOME=$D TEST_TMPDIR=$D TEST_WORKSPACE=_main timeout 110 /tmp/claude-0/s/192911261376/scratchpad/oncespike-wt/bazel-bin/core/zz_once_fuzz_${l}_test --jvm_flags="-Xmx1300m -Dprobe.file=$2 -Dprobe.lanes=$1 -Donce.budget=${3:-100} $4" --select-class=com.legend.lowering.ZzOnceProbeTest > $P/sp_$1.txt 2>&1
echo "$1 exit $?"
