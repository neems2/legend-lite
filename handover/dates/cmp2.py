import json,collections,re,sys
m=json.load(open(sys.argv[1] if len(sys.argv)>1 else 'main/out.json'))['out']; s=json.load(open(sys.argv[2] if len(sys.argv)>2 else 's1/out.json'))['out']
def cls(a,o):
    if isinstance(o,str): return 'NOORACLE'
    if isinstance(a,str): return 'refused'
    return 'right' if a==o else 'WRONG'
t=collections.Counter(); by=collections.defaultdict(lambda: collections.defaultdict(list)); msg=collections.Counter()
for k,(a,o) in m.items():
    b=s[k][0]; n,q=k.split(' | ',1); c=cls(a,o)+'>'+cls(b,s[k][1]); t[c]+=1; by[n][c].append(q.replace('t::','').replace('.all','').replace('%2026-',''))
    f=lambda x: re.sub(r'\[\d+:\d+\]','',re.sub(r's\d+','sN',x))[:300]
    if isinstance(o,str): msg['ORA '+f(o)]+=1
    if isinstance(b,str): msg['S1 '+f(b)]+=1
    if isinstance(a,str): msg['MAIN '+f(a)]+=1
    if o!=s[k][1]: msg['ORACLES DIFFER']+=1
print(t)
for a,b in msg.items(): print(b,a)
for n in by:
    print('##',n)
    for c,q in by[n].items(): print('   ',c,len(q),'; '.join(q) if len(q)<22 else 'ALL')
