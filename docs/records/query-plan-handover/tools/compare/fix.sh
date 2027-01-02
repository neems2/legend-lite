#!/bin/bash
# fix.sh: the fixed build (T19ddbg) against the parent (T18bdbg): the reviewer's random sets, then the author's sets; ends gen/f.final
S=/tmp/claude-0/s/729287805208/scratchpad; cd $S/t19; rm -f gen/f.final
nice -n 5 python3 cmp.py T18bdbg T19ddbg $S/t19/r/files-rand.txt 8 > gen/f-rand.out 2>&1; cp gen/bad.tsv gen/f-rand-bad.tsv
B=T19ddbg bash $S/t19/final2.sh f
echo FIXDONE > gen/f.final2
