#!/usr/bin/env bash
# launches.sh <A> <B> <door> <model> <launches> <pairs>: B's change from A, one figure a launch, the order turned each time
S=/tmp/claude-0/s/042001204567/scratchpad/s6
for i in $(seq 1 $5); do
  if [ $((i % 2)) = 1 ]; then l="$($S/paired.sh $1 $2 $3 $4 $6 2>&1 | tail -1)"; echo "AB $l"; else l="$($S/paired.sh $2 $1 $3 $4 $6 2>&1 | tail -1)"; echo "BA $l"; fi
done | python3 -I -c '
import re,sys,statistics as st
out=[]; ms=[]
for line in sys.stdin:
    m=re.search(r"median ([\d.]+) against ([\d.]+) ms; of a pair ([+-]?[\d.]+)%",line)
    if not m: print("unread:",line[:200]); continue
    a,b,p=map(float,m.groups())
    if line.startswith("BA"): a,b=b,a; p=100*(1/(1+p/100)-1)
    out.append(p); ms.append((a,b))
print(sys.argv[1:],"launches",len(out),"change by launch",[round(x,1) for x in out],"median %.1f%%"%st.median(out),"ms %.1f against %.1f"%(st.median(x[0] for x in ms),st.median(x[1] for x in ms)))
' "$1" "$2" "$3" "$4"
