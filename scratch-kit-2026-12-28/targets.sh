#!/bin/bash
# The targets a change of this program is held to before a push; prints one line a target.
cd ${1:-/home/user/legend-lite}; export PATH=/root/.local/bin:$PATH
bazel test --jobs=3 --local_test_jobs=2 --keep_going \
  //core:core_tests_normalizer //core:core_tests_compiler //core:core_tests_architecture //core:core_tests_model \
  //core:core_tests_resolver //core:core_tests_root //core:core_tests_integration //core:guardrails \
  //core:guardrails_edge //core:update_generated_4_test //compatibility/test-runner:guardrails \
  //parser-equivalence:update_ratchets_test > ${2:-/tmp/claude-0/s/042001204567/scratchpad/s6/bz.txt} 2>&1
echo "exit $?"; grep "^//.*\(PASSED\|FAILED\|TIMEOUT\|NO STATUS\)\|^ERROR" ${2:-/tmp/claude-0/s/042001204567/scratchpad/s6/bz.txt} | sed 's/  */ /g' | cut -c1-200 | sort -u
