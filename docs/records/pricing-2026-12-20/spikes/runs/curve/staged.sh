#!/bin/bash
# The curve spike with each let stored as a table first (the harness standing in for materialised lets): DuckDB's
# base case first (a check of the staging itself), then Snowflake and Databricks at their present sizes.
cd /home/user/legend-lite
export LEGENDLITE_PCT_CLOUD_PROPERTIES=$HOME/.legendlite/cloud-both.properties
L=/tmp/claude-0/s/192911261376/scratchpad/spikes/curve
timeout 1200 bazel test //core:pricing_spike_curve_test --test_output=streamed --cache_test_results=no \
  --test_env=SPIKE_STAGE=lets --test_env=SPIKE_SCEN=0 > $L/staged_DuckDB.log 2>&1
rc=$?; echo "EXIT $rc" >> $L/staged_DuckDB.log
[ $rc -eq 0 ] || exit 1
for db in Snowflake Databricks; do
  timeout 3600 bazel test //core:pricing_spike_curve_test --test_output=streamed --cache_test_results=no \
    --test_env=SPIKE_STAGE=lets --test_env=SPIKE_ONLY=$db --test_env=SPIKE_SIZES=1000,10000 > $L/staged_$db.log 2>&1
  echo "EXIT $?" >> $L/staged_$db.log
done
