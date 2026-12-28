#!/usr/bin/env bash
# the stack against main on the JVM, one run at a time; writes one line a run
S=/tmp/claude-0/s/042001204567/scratchpad/s6
out=$S/time/out4.txt; : > $out
for run in "$@"; do
  set -- ${run//,/ }
  echo "$3 $4: $1 against $2: $($S/paired.sh $1 $2 $3 $4 $5 2>&1 | tail -1)" >> $out
done
echo finished >> $out
