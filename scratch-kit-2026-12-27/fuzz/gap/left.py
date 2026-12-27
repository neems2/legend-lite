import re,sys,collections
"""left.py <answers> [width]: what the judge leaves, grouped by its words"""
answers=sys.argv[1]; w=int(sys.argv[2]) if len(sys.argv)>2 else 260
src=open('judge.py').read().split('kinds=collections.Counter()')[0]
exec(src)
sh=lambda t: re.sub(r"'[A-Za-z0-9_:$]*'","'..'",t)
g=collections.OrderedDict()
for l in open(answers):
    f=l.rstrip('\n').split('\t')
    if len(f)<5: continue
    ran=f[5] if len(f)>5 else ''
    if f[1].startswith('REFUSED IN') or f[1].startswith('REFUSED THOUGH') or ran.startswith('OTHER') or ran.startswith('CANNOT'):
        k=(f[1],sh(f[3])[:w] if not f[3].startswith('QueryPlan') else 'answered '+ran[:60])
        g.setdefault(k,[]).append((f[0],f[2][:110]))
for k,v in g.items():
    names=collections.Counter(n for n,_ in v)
    print(k[0],'|',k[1]); print('     ',len(v),dict(list(names.items())[:8]),v[0][1])
