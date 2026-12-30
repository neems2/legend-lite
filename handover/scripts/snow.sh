#!/bin/bash
# snow.sh <log> [filter]: the history suites on the account, from ll2
cd /home/user/ll2; export PATH=$PATH:/root/.local/bin; S=/tmp/claude-0/s/873238964811/scratchpad
LEGENDLITE_PCT_CLOUD_PROPERTIES=$HOME/.legendlite/cloud-pct.properties bazel test --jobs=8 --local_test_jobs=8 --keep_going --test_env=LEGENDLITE_PCT_CLOUD_PROPERTIES //core:history_loads_snowflake_test //core:history_milestoned_loads_snowflake_test ${2:+--test_filter=$2} --test_output=errors --test_timeout=3600 > $S/$1.log 2>&1
grep -E "error:|\.java:[0-9]+: |=>|PASSED|FAILED|TIMEOUT|FLAKY" $S/$1.log | cut -c1-300 | head -60
