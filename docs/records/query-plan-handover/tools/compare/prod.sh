#!/bin/bash
# prod.sh: the parent against the fixed build as the product runs them (no roads comparison); ends gen/prod.done
S=/tmp/claude-0/s/729287805208/scratchpad; cd $S/t19; rm -f gen/prod.done
nice -n 8 python3 cmp0.py T18bdbg T19ddbg $S/t19/r2/files.txt 8 > gen/prod-fresh.out 2>&1; cp gen/bad0.tsv gen/prod-fresh-bad.tsv
nice -n 8 python3 cmp0.py T18bdbg T19ddbg $S/t19/gen/vnfiles.txt 8 > gen/prod-vn.out 2>&1; cp gen/bad0.tsv gen/prod-vn-bad.tsv
nice -n 8 python3 cmp0.py T18bdbg T19ddbg $S/t19/gen/qfiles.txt 8 > gen/prod-q.out 2>&1; cp gen/bad0.tsv gen/prod-q-bad.tsv
echo DONE > gen/prod.done
