#!/bin/bash
# lists.sh DIR...: each folder's Pure programs as lite writes them for Snowflake and BigQuery, before (old) and after (new)
S=/tmp/claude-0/s/192911261376/scratchpad; cd $S/oncespike-wt; mkdir -p $S/tt1 $S/tt2
for L in Snowflake BigQuery; do l=$(echo $L | tr A-Z a-z); (export LEGENDLITE_PCT_CLOUD_PROPERTIES=$HOME/.legendlite/cloud-$l.properties; T=$S/tt1; [ $L = BigQuery ] && T=$S/tt2
  for off in true false; do [ $off = true ] && O=old || O=new; for d in "$@"; do rm -rf $S/better/$d/$L-$O; env TEST_TMPDIR=$T TEST_WORKSPACE=_main timeout 100 bazel-bin/core/zz_once_spike_test --jvm_flags="-Xmx1200m -Drange.off=$off -Dspike.pure=$S/better/$d -Dspike.pureout=$S/better/$d/$L-$O -Dspike.dumplane=$L" --select-class=com.legend.integration.ZzOnceSpikeTest 2>&1 | grep -E "PURE|Exception" | sed "s/^/$L $O /"; done; done) & done; wait
