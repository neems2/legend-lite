import json, statistics as st
P='/tmp/claude-0/s/192911261376/scratchpad/probe/sfb/jv/'
nodes=[int(l.split()[1]) for l in open(P+'log_ts_h0.txt') if l.startswith('NODES')]
c=json.load(open(P+'ts2.json')); b=lambda xs: min(x[0] for x in xs if x[0] is not None)
rows=sorted((nodes[int(n[2:])], b(c[n]['ts']), b(c[n]['jv/ts_100']), n) for n in c)
lo=0
for hi in (50,100,150,200,250,300,350,400,500,700,1000,2000,10**12):
    g=[r for r in rows if lo<=r[0]<hi]
    if g and sum(r[0] for r in g): print('%6d..%-13d %3d statements: compile %5.0f -> %5.0f ms, saved %6.1f ms each, %.0f ms per 1000 nodes' % (lo,hi,len(g),st.mean(r[1] for r in g),st.mean(r[2] for r in g),st.mean(r[1]-r[2] for r in g), 1000*sum(r[1]-r[2] for r in g)/sum(r[0] for r in g)))
    lo=hi
tot=sum(r[1]-r[2] for r in rows)
for g in (0,100,150,200,250,300,400,500,1000):
    k=[r for r in rows if r[0]>=g]
    print('limit', g, 'statements', len(k), 'of the', round(tot/1000,1), 's saved it keeps', round(sum(r[1]-r[2] for r in k)/1000,1))
print('all', len(nodes), 'median nodes', st.median(nodes), 'max', max(nodes), 'over 1000:', sum(n>=1000 for n in nodes), 'over 2000:', sum(n>=2000 for n in nodes))
