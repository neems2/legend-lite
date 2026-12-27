#!/usr/bin/env bash
# bz.sh <log> <targets…>: test in the main tree, at whatever is checked out there
cd /home/user/legend-lite; export PATH=/root/.local/bin:$PATH; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
log=$1; shift
bazel test --lockfile_mode=error --keep_going --jobs=3 --local_test_jobs=2 --noshow_progress --test_output=errors --test_summary=terse "$@" > $log 2>&1; echo "exit $?" >> $log
