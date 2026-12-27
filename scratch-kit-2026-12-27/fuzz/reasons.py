import re,sys,collections
pre,fa,fb=sys.argv[1:4]
def load(p):
    out={}; cur=None
    for l in open(p,errors='replace'):
        m=re.match(r'^=+\s*('+pre+r'_\d+)',l)
        if m: cur=m.group(1); out[cur]=[]
        elif cur: out[cur].append(l.rstrip('\n'))
    return out
A,B=load(fa),load(fb)
kinds=collections.Counter()
for m in A:
    if any('StackOverflow' in l for l in A[m]) or A[m]==B[m]: continue
    x=[l for l in A[m] if l not in set(B[m])]; y=[l for l in B[m] if l not in set(A[m])]
    for p,q in zip(x,y):
        w=lambda t: re.findall(r"(\S+)=Withheld\(reason=(.*?), feature=",t)
        P,Q=dict(w(p)),dict(w(q))
        for k in sorted(set(P)|set(Q)):
            if P.get(k)!=Q.get(k): print(m,k); print('   was',(P.get(k) or 'written')[:230]); print('   now',(Q.get(k) or 'written')[:230]); kinds[(k in P,k in Q)]+=1
        if P==Q: print(m,'same withheld; other part differs'); 
    if len(x)!=len(y): print(m,'lines',len(x),len(y))
print(kinds)
