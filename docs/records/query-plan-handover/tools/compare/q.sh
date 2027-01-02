#!/bin/bash
# q.sh <tag>: this piece's own set, the parent (T18bdbg) against this build (T19dbg); ends gen/<tag>.done
S=/tmp/claude-0/s/729287805208/scratchpad; cd $S/t19; rm -f gen/$1.done
nice -n 5 python3 cmp.py T18bdbg ${B:-T19dbg} $S/t19/gen/qfiles.txt 6 > gen/$1-q.out 2>&1; cp gen/bad.tsv gen/$1-q-bad.tsv 2>/dev/null
echo DONE > gen/$1.done
