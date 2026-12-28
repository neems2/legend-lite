#!/usr/bin/env bash
# cidone.sh <sha>: waits until no check of the commit is running, then prints the summary
S=/tmp/claude-0/s/042001204567/scratchpad/s6; c=$1
for i in $(seq 1 60); do $S/ci.sh $c > $S/cidone-${c:0:10}.txt 2>&1; if ! grep -q "in_progress\|queued" $S/cidone-${c:0:10}.txt && grep -q success $S/cidone-${c:0:10}.txt; then break; fi; sleep 45; done; cat $S/cidone-${c:0:10}.txt
