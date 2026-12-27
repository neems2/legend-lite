#!/usr/bin/env bash
# final.sh <launches> <pairs>: 628 and 633 against main in the browser's four cells, paired; one line a cell in final.txt
S0=/tmp/claude-0/s/042001204567/scratchpad; S=$S0/s6; B=$S/bench; o=$B/final.txt; mkdir -p $B/plainpairs
for n in p628n p633c; do for c in "$B/projects.json json engine" "$B/trading.json json engine" "$S0/big/model.pure lite lite" "$B/trading.pure lite lite"; do set -- $c
  $B/pairs.sh main4 $n $1 $2 ${L:-3} ${P:-30} $3 >> $o 2>&1; done; done; echo "done" >> $o
