import re,sys,difflib
pre,fa,fb=sys.argv[1:4]; only=set(sys.argv[4:])
def load(p):
    out={}; cur=None
    for l in open(p,errors='replace'):
        m=re.match(r'^=+\s*('+pre+r'_\d+)',l)
        if m: cur=m.group(1); out[cur]=[]
        elif cur: out[cur].append(l.rstrip('\n'))
    return out
A,B=load(fa),load(fb)
for m in A:
    if only and m not in only: continue
    if any('StackOverflow' in l for l in A[m]) or A[m]==B[m]: continue
    x=[l for l in A[m] if l not in set(B[m])]; y=[l for l in B[m] if l not in set(A[m])]
    for p,q in zip(x,y):
        s=difflib.SequenceMatcher(None,p,q,autojunk=False) if len(p)<6000 else None
        i=0
        while i<min(len(p),len(q)) and p[i]==q[i]: i+=1
        j=0
        while j<min(len(p),len(q))-i and p[-1-j]==q[-1-j]: j+=1
        a=max(0,p.rfind('=Withheld',0,i)-60) if '=Withheld' in p[:i] else max(0,i-160)
        print(m,'...'+p[max(0,i-150):i][-150:]); print('   was',p[i:len(p)-j][:330]); print('   now',q[i:len(q)-j][:330])
