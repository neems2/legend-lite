"""clean.py <A> <B>: of the models in which build A withholds nothing but a class of several sets, how many are the same in B"""
import re,sys,collections
def load(p):
    out={};cur=None
    for l in open(p,errors='replace'):
        m=re.match(r'^=+\s*(\S+)',l)
        if m: cur=m.group(1); out[cur]=[]
        elif cur: out[cur].append(re.sub(r' withheld=\w*:?\[[^\]]*\],','',l.rstrip('\n')))
    return out
A,B=load(sys.argv[1]),load(sys.argv[2])
def gaps(ls):
    r=[]
    for l in ls:
        if 'MappingDefinition(' in l:
            for k,w in re.findall(r"([^\s{]\S*)=Withheld\(reason='(.*?)', feature=",l):
                w='; '.join(x for x in w.split('; ') if not re.match(r'class is mapped through multiple|\.all\(\) over multi-set',x))
                if w and not w.startswith('no predicate binding was emitted'): r.append((k,w))
        if 'RAISED NotImplementedException' in l or 'is not supported' in l or 'unknown function' in l or 'routed under two owners' in l: r.append(('',l.strip()[:200]))
    return r
n=same=0; bad=[]
for m in A:
    if gaps(A[m]): continue
    n+=1
    if A[m]==B.get(m): same+=1
    else: bad.append(m)
print('models',len(A),'with nothing withheld on the first build',n,'the same on the second',same,'otherwise',bad[:20])
for m in bad[:3]:
    for x,y in [(x,y) for x,y in zip(A[m],B[m]) if x!=y][:3]: print(m,'\n - ',x[:300],'\n + ',y[:300])
