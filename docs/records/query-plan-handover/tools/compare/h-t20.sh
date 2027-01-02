#!/bin/bash
# h.sh <tag>: trial 20's own set, the parent (T19cdbg) against B (default T20dbg); ends gen/<tag>.done
S=/tmp/claude-0/s/729287805208/scratchpad; cd $S/t20; rm -f gen/$1.done
nice -n 5 python3 cmp.py T19cdbg ${B:-T20dbg} $S/t20/gen/hfiles.txt ${N:-8} > gen/$1-h.out 2>&1; cp gen/bad.tsv gen/$1-h-bad.tsv 2>/dev/null
echo DONE > gen/$1.done
