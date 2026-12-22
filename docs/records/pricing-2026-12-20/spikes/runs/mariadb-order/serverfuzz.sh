#!/bin/bash
# serverfuzz.sh <ClickHouse|MySQL|MariaDB|Trino> <seed> <n> <budget> [seconds]: random programs on a database whose server Bazel unpacks
P=/tmp/claude-0/s/192911261376/scratchpad/probe
l=$(echo $1 | tr 'A-Z' 'a-z')
R=/tmp/claude-0/s/192911261376/scratchpad/oncespike-wt/bazel-bin/core/zz_once_fuzz_${l}_test
D=/var/tmp/pgwrap/sf_$1_$2_$4; mkdir -p $D; cd $D
env HOME=$D TEST_TMPDIR=$D TEST_WORKSPACE=_main timeout ${5:-170} $R \
  --jvm_flags="-Xmx1300m -Dfuzz.seed=$2 -Dfuzz.n=$3 -Dprobe.lanes=$1 -Donce.budget=$4 $6" --select-class=com.legend.lowering.ZzOnceFuzzTest > $P/sf_$1_$2_$4.txt 2>&1
echo "$1 $2 $4 exit $?"
