import re,collections
src=open('/tmp/claude-0/s/042001204567/scratchpad/s6/s2/movedkinds.py').read().split("A,B=rd")[0]; exec(src)
A,B=rd(F+'moved1.fa'),rd(F+'moved1.fb')
def inline(s):
    # each WITH's text put back where its name stands
    s=s[s.index('statement=')+10:].strip()
    m=re.match(r'WITH (__let\d+ AS \(.*)',s)
    if not m: return s,0
    lets={}; i=5
    while True:
        n=re.match(r'(__let\d+) AS \(',s[i:]); name=n.group(1); j=i+n.end(); d=1
        while d: d+= {'(':1,')':-1}.get(s[j],0); j+=1
        lets[name]=s[i+n.end():j-1]; i=j
        if s[i:i+2]==', ': i+=2; continue
        break
    body=s[i:].strip()
    for _ in range(5):
        for k,v in lets.items():
            body=re.sub(r'FROM '+k+r'(?!\d) AS (\w+)',lambda m:'FROM ('+v+') AS '+m.group(1),body); body=re.sub(r'JOIN '+k+r'(?!\d) AS (\w+)',lambda m:'JOIN ('+v+') AS '+m.group(1),body); body=re.sub(r'FROM '+k+r'(?!\d)',lambda m:'FROM ('+v+')',body)
    return body,len(lets)
canon=lambda s:re.sub(r'\s+','',re.sub(r'\bt\d+\b','tN',s))
c=collections.Counter()
for m in A:
    for k,v in A[m].items():
        x=B.get(m,{}).get(k)
        if x is None or x==v or not k.strip().startswith('Q') or 'statement=' not in v or 'statement=' not in x: continue
        a,na=inline(v); b,nb=inline(x); same=canon(a)==canon(b); c[(na,nb,same)]+=1
        if not same: i=next((i for i,(p,q) in enumerate(zip(canon(a),canon(b))) if p!=q),-1); print('##',m,k.strip()[:60],na,nb,len(a),len(b)); print('  A',canon(a)[max(0,i-60):i+100]); print('  B',canon(b)[max(0,i-60):i+100])
print(c)
