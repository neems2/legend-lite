# moved.py <a> <b> <out> <files>: cuts the models whose answers are given in both builds and differ into <out>.txt
import sys,re
F='/tmp/claude-0/s/042001204567/scratchpad/s6/fuzz/'
a,b,out=sys.argv[1:4]; text=[]
def rd(p):
    r={};cur=None
    for l in open(p):
        if l.startswith('== '): cur=l[3:].strip(); r[cur]={}; continue
        if cur and '\t' in l: k,v=l.rstrip('\n').split('\t',1); r[cur][k]=v
    return r
n=0
for f in sys.argv[4:]:
    A,B=rd(F+f+'.'+a),rd(F+f+'.'+b); ids=set()
    for m in A:
        for k,v in A[m].items():
            w=B.get(m,{}).get(k)
            if w is not None and w!=v and not (v.startswith(('RAISED','THREW')) or w.startswith(('RAISED','THREW'))): ids.add(m); n+=1
    parts=re.split(r'(?m)^(?=== |=== )',open(F+f+'.txt').read())
    for p in parts:
        h=re.sub(r'^=+ *','',p.split('\n',1)[0]).strip()
        if h in ids: text.append(p)
open(F+out+'.txt','w').write(''.join(text)); print(n,'answers in',len(text),'models')
