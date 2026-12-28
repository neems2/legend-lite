#!/usr/bin/env bash
# ab.sh <before classes> <after classes> <launches> <runs> <models...>: the two builds in turn, the middle of the launches
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
S=/tmp/claude-0/s/042001204567/scratchpad/s6; D=$S/joins; J=$S/bench/jdk/bin; O=/tmp/claude-0/s/042001204567/scratchpad/wt/ops
a=$1; b=$2; n=$3; runs=$4; shift 4; mkdir -p $D/jc; $J/javac -nowarn -proc:none -cp "$a:$(ls $S/time/jars/*.jar | tr '\n' ':')" -d $D/jc $D/Joins.java 2>&1 | grep -v "^Note"
rm -f $D/ab.*.txt
for i in $(seq 1 $n); do for w in before after; do c=$a; [ $w = after ] && c=$b
 $J/java -Xss16m -Xmx3g -cp "$D/jc:$c:$(ls $S/time/jars/*.jar | tr '\n' ':'):$O/core/src/main/resources:$O/core/src/main/edge" Joins com.legend.compiler.spec.edition.Edition $runs "$@" >> $D/ab.$w.txt 2>&1; done; done
python3 - <<'P'
import re,statistics as st,collections
D='/tmp/claude-0/s/042001204567/scratchpad/s6/joins/'
def load(w):
    d=collections.defaultdict(list)
    for l in open(D+f'ab.{w}.txt'):
        m=re.match(r'(\w+)\s+(\S+)\s+([\d.]+) ms\s+([\d.]+) MB\s+mistakes (\d+)',l)
        if m: d[m[1],m[2]].append((float(m[3]),float(m[4]),int(m[5])))
        else: print('?',l[:200])
    return d
a,b=load('before'),load('after')
for k in a:
    x=[v[0] for v in a[k]]; y=[v[0] for v in b[k]]
    print(f"{k[0]:7}{k[1]:14} {st.median(x):6.1f} -> {st.median(y):6.1f} ms  {100*(st.median(y)/st.median(x)-1):+5.1f}%   MB {a[k][0][1]:.1f} -> {b[k][0][1]:.1f}   mistakes {a[k][0][2]}/{b[k][0][2]}   {x} {y}")
P
