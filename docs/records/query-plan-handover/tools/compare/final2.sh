#!/bin/bash
# final.sh <tag>: every set, the parent build (T18bdbg) against T19cdbg; ends gen/<tag>.final
S=/tmp/claude-0/s/729287805208/scratchpad; cd $S/t19; export B=${B:-T19cdbg}; rm -f gen/$1.final
$S/t19/q.sh $1
$S/t19/probes.sh $1
cd $S/t19; nice -n 5 python3 cmp.py T18bdbg $B $S/t19/gen/vnfiles.txt 6 > gen/$1-vn.out 2>&1; cp gen/bad.tsv gen/$1-vn-bad.tsv
cd $S/t19/x; nice -n 5 python3 two.py tdsg T18bdbg $B > ../gen/$1-g.out 2>&1; nice -n 5 python3 two.py tdsm T18bdbg $B > ../gen/$1-m.out 2>&1
echo FINALDONE > $S/t19/gen/$1.final
