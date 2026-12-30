#!/bin/bash
cd /home/user/ll2; export PATH=$PATH:/root/.local/bin; S=/tmp/claude-0/s/873238964811/scratchpad
bazel test --jobs=4 --local_test_jobs=3 --keep_going --test_output=errors "$@" > $S/loc.log 2>&1
grep -E "error:|\.java:[0-9]+: |=>|FAILED|TIMEOUT|FLAKY|Executed|not ok|AssertionError|Error:" $S/loc.log | cut -c1-300 | head -60
