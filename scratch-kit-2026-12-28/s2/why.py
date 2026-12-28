import sys,re,collections,subprocess
sys.argv=['x','moved1.fa','moved1.fb']
src=open('/tmp/claude-0/s/042001204567/scratchpad/s6/s2/movedkinds.py').read().split("A,B=rd")[0]
exec(src)
A,B=rd(F+'moved1.fa'),rd(F+'moved1.fb')
txt={}
for p in re.split(r'(?m)^(?==== )',open(F+'moved1.txt').read()):
    if p.strip(): txt[p.split('\n',1)[0].strip('= \n')]=p
ref=re.compile(r"property='(\w+)'|property=(\w+)")
seen=collections.Counter()
for m in A:
    for k,v in A[m].items():
        x=B.get(m,{}).get(k)
        if x is None or x==v or '$class$' not in k or v.startswith('RAISED'): continue
        ra=re.findall(r'error=NotImplementedException:[\w.]*: (.{0,240})',v); rb=re.findall(r'error=NotImplementedException:[\w.]*: (.{0,240})',x)
        d=[(p,q) for p,q in zip(ra,rb) if p!=q]
        kind=tuple(re.sub(r"'[^']*'|\d+",'_',s)[0:60] for s in (d[0] if d else ('?','?')))
        seen[kind]+=1
        if seen[kind]>1: continue
        s=re.search(r'\$set\$(\w+)',k); s=s.group(1) if s else None
        print('##',m,k.strip(),len(ra),len(rb)); print('   A',d[0][0][:260] if d else '?'); print('   B',d[0][1][:260] if d else '?')
        c=re.search(r'\$class\$(r::\w+)',k).group(1)
        for l in txt[m].split('\n'):
            if re.match(r'\s*\*?'+re.escape(c)+r'(\['+(s or r'\w+')+r'\]|:)',l): print('   |',l.strip()[:700])
print(seen.most_common(40))
