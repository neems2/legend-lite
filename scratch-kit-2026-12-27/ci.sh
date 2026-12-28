#!/usr/bin/env bash
# ci.sh <sha...>: each commit's checks, counted, and the failed ones by name
R=repos/neems2/legend-lite; S=/tmp/claude-0/s/042001204567/scratchpad/s6
for c in "$@"; do for p in 1 2; do gh api "$R/commits/$c/check-runs?per_page=100&page=$p" --jq '.check_runs[]|"\(.conclusion // .status)\t\(.name)\t\(.id)"'; done > $S/ci-${c:0:10}.txt; echo "${c:0:10} $(cut -f1 $S/ci-${c:0:10}.txt | sort | uniq -c | tr '\n' ' ')"; grep -v "^success\|^skipped\|^in_progress\|^queued\|^neutral" $S/ci-${c:0:10}.txt | head -${N:-8}; done; date -u +%H:%M:%S
