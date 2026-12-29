#!/usr/bin/env bash
# cifail2.sh <commit>: names each failing test of a commit whose CI has ended, its shards read side by side
S=/tmp/claude-0/s/042001204567/scratchpad/s6; R=repos/neems2/legend-lite; D=$S/ci/${1:0:10}; mkdir -p $D
gh api "$R/commits/$1/check-runs?per_page=100" > $D/runs.json
run=$(gh api "$R/actions/runs?head_sha=$1&per_page=20" --jq '.workflow_runs[]|select(.name=="gates")|.id' | head -1)
for p in 1 2; do gh api "$R/actions/runs/$run/artifacts?per_page=100&page=$p" --jq '.artifacts[]|"\(.id) \(.name)"'; done > $D/artifacts
one() { n=$1; id=$(grep -E "lane-(early-)?$n\$|$n\$" $D/artifacts | head -1 | cut -d' ' -f1); [ -z "$id" ] && { echo "no artifact for $n"; return; }
  mkdir -p $D/$n; timeout 50 gh api "$R/actions/artifacts/$id/zip" > $D/$n.zip && (cd $D/$n && unzip -qo ../$n.zip); rm -f $D/$n.zip; }
for n in $(jq -r '.check_runs[]|select(.conclusion=="failure")|.name' $D/runs.json | grep -o "shard-[0-9]*" | sort -u); do one $n & done; wait
