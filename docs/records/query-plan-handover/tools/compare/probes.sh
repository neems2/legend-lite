#!/bin/bash
# probes.sh <tag>: every probe, the parent build (T18dbg) against this one (T19dbg), roads compared on this one; ends $S/t19/gen/<tag>.done
S=/tmp/claude-0/s/729287805208/scratchpad; cd $S/t19; tag=$1; rm -f $S/t19/gen/$tag.done
run() { nice -n 5 python3 cmp.py T18bdbg ${B:-T19dbg} $2 6 > $S/t19/gen/$tag-$1.out 2>&1; cp $S/t19/gen/bad.tsv $S/t19/gen/$tag-$1-bad.tsv 2>/dev/null; }
run tds $S/t17/gen/tdsfiles.txt
run v0 $S/t18/gen/vfiles.txt
run v1 $S/t18/gen/v1files.txt
run tds1 $S/t17/gen/tdsfiles1.txt
[ "$2" = quick ] || run class $S/t17/gen/files.txt
[ "$2" = quick ] || run wa $S/t18/gen/wafiles.txt
echo PROBESDONE > $S/t19/gen/$tag.done
