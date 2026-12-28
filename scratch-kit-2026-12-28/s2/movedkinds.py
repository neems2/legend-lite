import sys,re,collections
F='/tmp/claude-0/s/042001204567/scratchpad/s6/fuzz/'
def rd(p):
    r={};cur=None
    for l in open(p):
        if l.startswith('== '): cur=l[3:].strip(); r[cur]=collections.OrderedDict(); continue
        if cur and '\t' in l: k,v=l.rstrip('\n').split('\t',1); r[cur][k]=v
    return r
A,B=rd(F+sys.argv[1]),rd(F+sys.argv[2]); n=int(sys.argv[3]) if len(sys.argv)>3 else 1; w=int(sys.argv[4]) if len(sys.argv)>4 else 130
g=collections.defaultdict(list)
for m in A:
    for k,v in A[m].items():
        x=B.get(m,{}).get(k)
        if x is None or x==v or v.startswith(('RAISED','THREW')) or x.startswith(('RAISED','THREW')): continue
        kind='query' if k.strip().startswith('Q') else 'record' if 'MappingDefinition(' in v[:60] else 'function' if '$' in k else 'other'
        i=next((i for i,(p,q) in enumerate(zip(v,x)) if p!=q),min(len(v),len(x)))
        f=lambda s:re.sub(r'\d+','N',s[max(0,i-12):i+26])
        g[(kind,f(v),f(x))].append((m,k.strip()[:90],v[max(0,i-w):i+w],x[max(0,i-w):i+w]))
c=collections.Counter()
for q,e in g.items(): c[q[0]]+=len(e)
print(dict(c),len(g),'kinds')
for q,e in sorted(g.items(),key=lambda e:-len(e[1])):
    if q[0]=='record': continue
    print('##',len(e),q)
    for t in e[:n]: print('   ',t[0],t[1]); print('     A',t[2]); print('     B',t[3])
