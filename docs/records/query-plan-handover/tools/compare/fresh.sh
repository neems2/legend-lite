#!/bin/bash
# fresh.sh: waits for fix.sh, then six fresh random sets (40,000) on the parent against the fixed build; ends gen/fresh.done
S=/tmp/claude-0/s/729287805208/scratchpad; cd $S/t19; rm -f gen/fresh.done
while [ ! -f gen/f.final2 ]; do sleep 10; done
nice -n 5 python3 cmp.py T18bdbg T19ddbg $S/t19/r2/files.txt 8 > gen/fresh.out 2>&1; cp gen/bad.tsv gen/fresh-bad.tsv
echo DONE > gen/fresh.done
