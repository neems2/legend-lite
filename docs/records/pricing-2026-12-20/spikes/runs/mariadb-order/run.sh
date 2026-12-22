#!/bin/bash
# nofix/run.sh <seed> <n> <budget>: MariaDB, #423's rule off against on, WITHOUT the MariaDB fix
P=/tmp/claude-0/s/192911261376/scratchpad/probe
R=/tmp/claude-0/s/192911261376/scratchpad/oncespike-wt/bazel-bin/core/zz_once_fuzz_mariadb_test
D=/var/tmp/pgwrap/nofix_$1_$3; mkdir -p $D; cd $D
env HOME=$D TEST_TMPDIR=$D TEST_WORKSPACE=_main timeout 170 $R \
  --jvm_flags="-Xmx1300m -Dfuzz.seed=$1 -Dfuzz.n=$2 -Dprobe.lanes=MariaDB -Donce.budget=$3 -Dinner.off=true" --select-class=com.legend.lowering.ZzOnceFuzzTest > $P/nofix/$1_$3.txt 2>&1
echo "$1 $3 exit $?"
