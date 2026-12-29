import re,sys,collections,os
now,new,models=sys.argv[1:4]
def load(p):
    o=collections.OrderedDict()
    for l in open(p,errors='replace'):
        l=l.rstrip('\n'); m=re.match(r'(\S+\.pure) (\|.*?) => (.*)$',l)
        if m: o[(m[1],m[2])]=m[3]
        else:
            m=re.match(r'(\S+\.pure) (LITE|ENGINE|model|no runtime)(.*)$',l)
            if m: o[(m[1],m[2])]=m[3]
    return o
cache={}
def tables(f):
    if f not in cache:
        t=open(os.path.join(models,f)).read(); d={}
        for m in re.finditer(r'Table (\w+)\s*\(((?:[^()]|\([^()]*\))*)\)',t): d[m[1]]={c.strip().split()[0].strip('"') for c in re.split(r',(?![^(]*\))',m[2]) if c.strip()}
        cache[f]=d
    return cache[f]
def wrong(f,sql):
    d=tables(f); al={m[2]:m[1] for m in re.finditer(r'(?:FROM|JOIN) (\w+) AS (t\d+)',sql)}
    return sorted({f'{al[m[1]]}.{m[2]}' for m in re.finditer(r'\b(t\d+)\.(\w+)',sql) if m[1] in al and al[m[1]] in d and m[2] not in d[al[m[1]]]})
a,b=load(now),load(new); kinds=collections.Counter(); ex={}
for k in a:
    x,y=a[k],b.get(k,'(none)')
    if x==y:
        kinds['same']+=1
        if x.startswith('statement=') and wrong(k[0],x): kinds['same, both wrong']+=1; ex.setdefault('same, both wrong',(k,x,y))
        continue
    def kind(v):
        if v.startswith('statement='):
            w=wrong(k[0],v); return 'SQL naming a missing column' if w else ('SQL with a NULL key' if 'CAST(NULL' in v or 'NULL AS' in v else 'SQL')
        if k[1] in('LITE','ENGINE'): return 'compile '+('ok' if v.strip()=='[]' else 'refused')
        return 'refused: '+re.sub(r"'[^']*'",'_',v)[:110]
    kk=f'{kind(x)}  ->  {kind(y)}'; kinds[kk]+=1; ex.setdefault(kk,(k,x,y))
for k,n in kinds.most_common(): print(n,k)
if len(sys.argv)>4:
    for k,(q,x,y) in ex.items():
        if re.search(sys.argv[4],k): print('\n##',k,'\n',q,'\n  main:',x[:900],'\n  new: ',y[:900])
