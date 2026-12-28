#!/usr/bin/env bash
S=/tmp/claude-0/s/042001204567/scratchpad/s6; cd $S/fuzz
bash $S/s2/rand.sh t7b $S/cg-t7b/classes c1b $S/cg-c1b/classes g901 g902 p-lines p-rows
bash $S/s2/real.sh t7b c1b g901 g902 p-lines p-rows
bash $S/s2/rand.sh t7b $S/cg-t7b/classes late $S/cg-late/classes g901 g902 p-lines p-rows
echo "mistakes found late: $(cat *.late.*.log | grep -c '\[late')"
cat *.late.*.log | grep '\[whole' | grep MISTAKE | cut -c1-180 | sort | uniq -c | sort -rn | head
date -u +%H:%M:%S
