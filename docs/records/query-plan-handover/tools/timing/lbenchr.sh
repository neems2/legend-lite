#!/bin/bash
# lbenchr.sh <queries.tsv> <variant1> <variant2> [rounds]: a resolved statement's lowering alone, each order in turn, mean µs
S=/tmp/claude-0/s/729287805208/scratchpad; J=/root/.cache/bazel/_bazel_root/878f58c00dceca930022a550d9710593/external/rules_java++toolchains+remotejdk25_linux/bin
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
q=$1; a=$2; b=$3; n=${4:-4}; out=$S/t1/lbenchr.$$.out; : > $out
for r in $(seq 1 $n); do if (( r % 2 )); then pair="$a $b"; else pair="$b $a"; fi; for v in $pair; do printf '%s\t' $v >> $out; $J/java --enable-native-access=ALL-UNNAMED -Xmx3g -Xss64m -cp "$S/t1/$v:$S/t1/lbrcls:$(paste -sd: $S/cp/now.list)" com.legend.planner.LowerBenchR $S/prof/qstress/trading-qs.pure stress::RT $q 6 8 2>&1 | tail -1 >> $out; done; done
python3 - "$q" "$out" "$a" "$b" <<'PY'
import sys
q,out,a,b=sys.argv[1:5]
rows={a:[],b:[]}
for l in open(out):
    p=l.rstrip('\n').rstrip('\t').split('\t')
    if p[0] in rows:
        try: rows[p[0]].append([float(x) for x in p[1:]])
        except ValueError: print("bad", l[:300])
names=[l.split('\t')[0] for l in open(q) if l.strip()]
for i,n in enumerate(names):
    xs=[r[i] for r in rows[a]]; ys=[r[i] for r in rows[b]]
    x=sum(xs)/len(xs); y=sum(ys)/len(ys)
    print(f"{n}\t{a} {x:.1f}\t{b} {y:.1f}\t{(y/x-1)*100:+.0f}%\t{a} {min(xs):.1f}-{max(xs):.1f}\t{b} {min(ys):.1f}-{max(ys):.1f}")
PY
