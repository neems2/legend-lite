import re,collections,sys
whole=open(sys.argv[3]).read(); models={}
for part in re.split(r'^=== ',whole,flags=re.M)[1:]:
    n,_,b=part.partition('\n'); models[n]=b
def load(p):
    out={};cur=None
    for l in open(p,errors='replace'):
        m=re.match(r'^=+\s*(\S+)',l)
        if m: cur=m.group(1); out[cur]=[]
        elif cur: out[cur].append(l.strip())
    return out
A,B=load(sys.argv[1]),load(sys.argv[2])
S=re.compile(r'^\s*Mapping (r::\w+)|^\s*(\*?)(r::C\d+)(?:\[(\w+)\])?(?: extends \[(\w+)\])?: (\w+)([^\n]*(?:\n(?!\s*\*?r::|\s*\)|\s*Mapping)[^\n]*)*)',re.M)
def sets(m):
    cur=None; out=[]
    for x in S.finditer(models[m]):
        if x.group(1): cur=x.group(1); continue
        out.append(dict(mp=cur,root=x.group(2)=='*',cl=x.group(3),id=x.group(4) or x.group(3).replace('::','_'),ext=x.group(5),kind=x.group(6),body=x.group(7)))
    return out
def whole_of(ss,s,seen=()):
    b=s['body']
    if s['ext'] and s['ext'] not in seen:
        for t in ss:
            if t['id']==s['ext']: b+=' <EXT> '+whole_of(ss,t,seen+(s['ext'],)); break
    return b
c=collections.Counter(); left=[]
for m in B:
    old=set(A[m]); seen=set(); ss=sets(m)
    for l in B[m]:
        x=re.match(r"TypeInferenceException: in function '([^']*)': relation has no column '(\w+)'",l)
        if not x or l in old or l in seen: continue
        seen.add(l); fn,col=x.groups()
        a=re.match(r'(r::\w+)\$class\$(r::\w+?)(?:\$set\$(\w+))?$',fn); mp,cl,st=a.groups()
        h=[s for s in ss if s['mp']==mp and s['cl']==cl and (s['id']==st if st else s['root'])] or [s for s in ss if st and s['id']==st and s['cl']==cl] or [s for s in ss if s['mp']==mp and s['cl']==cl and not st] or [s for s in ss if s['cl']==cl and not st and s['root']]
        if not h: c['set not found']+=1; left.append((m,l[:140])); continue
        b=whole_of(ss,h[0])
        inl=re.findall(r'Inline ?\[(\w+)\]',b); more=''
        for i in inl:
            for t in ss:
                if t['id']==i: more+=whole_of(ss,t)
        if '~groupBy' in b: k='grouped'
        elif re.search(r'(?<!\w)'+col+r' ?\([^;]*?\) ?Otherwise',b+more) and col in ('s','n','f','d','k','l','id'): k='an Otherwise block named like a column'
        elif inl and any(t['mp']!=mp for i in inl for t in ss if t['id']==i): k='an Inline of another mapping\'s set'
        elif h[0]['kind']=='AggregationAware' and '~groupBy' in models[m]: k='aggregation aware'
        else: k='OTHER '+h[0]['kind']; left.append((m,l[:140],b[:1100]))
        c[k]+=1
print(c)
for o in left[:int(sys.argv[4]) if len(sys.argv)>4 else 6]: print(o)
