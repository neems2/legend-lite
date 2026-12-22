#!/bin/bash
# The curve spike on Snowflake (Small, its present size), with the recursion's cap in the join.
cd /home/user/legend-lite
export LEGENDLITE_PCT_CLOUD_PROPERTIES=$HOME/.legendlite/cloud-both.properties
timeout 3600 bazel test //core:pricing_spike_curve_test --test_output=streamed --cache_test_results=no \
  --test_env=SPIKE_ONLY=Snowflake --test_env=SPIKE_SIZES=1000,10000 \
  > /tmp/claude-0/s/192911261376/scratchpad/spikes/curve/cloud_Snowflake2.log 2>&1
echo "EXIT $?" >> /tmp/claude-0/s/192911261376/scratchpad/spikes/curve/cloud_Snowflake2.log
