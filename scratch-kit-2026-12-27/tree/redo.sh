#!/usr/bin/env bash
# redo.sh <answers a> <answers b> <models> <classes b>: the models that differ, answered again by b's classes and compared with a's
S=/tmp/claude-0/s/042001204567/scratchpad/s6; cd $S/fuzz; export SCRIPTS=$S/scripts1
python3 - $1 $2 $3 <<'PY'
import sys,re
a,b,models=sys.argv[1:4]
def read(p):
    d={};cur=None
    for l in open(p,encoding='utf-8',errors='replace'):
        if l.startswith('== '): cur=l[3:].strip(); d[cur]=[]
        elif cur: d[cur].append(l)
    return d
x,y=read(a),read(b); whole=open(models).read(); parts={}
for t in whole.split('=== ')[1:]: parts[t.split('\n',1)[0].strip()]=t
bad=[k for k in x if x[k]!=y.get(k)]
open('redo.txt','w').write(''.join('=== '+parts[k] if parts[k].endswith('\n') else '=== '+parts[k]+'\n' for k in bad))
open('redo.a','w').write(''.join('== '+k+'\n'+''.join(x[k]) for k in bad))
print(len(bad),'models again')
PY
bash run.sh $4 $S/fuzz/redo.txt $S/fuzz/redo.b 2 > /dev/null 2>&1
python3 - <<'PY'
def read(p):
    d={};cur=None
    for l in open(p,encoding='utf-8',errors='replace'):
        if l.startswith('== '): cur=l[3:].strip(); d[cur]=[]
        elif cur: d[cur].append(l.rstrip('\n'))
    return d
x,y=read('redo.a'),read('redo.b'); n=0
for k in x:
    if x[k]!=y.get(k):
        n+=1; print('==',k)
        for p,q in zip(x[k],y.get(k,[])):
            if p!=q: print('  <',p[:230]); print('  >',q[:230])
print(n,'models still differ')
PY
