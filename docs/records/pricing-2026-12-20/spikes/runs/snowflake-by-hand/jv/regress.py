import json, sys, statistics as st
P='/tmp/claude-0/s/192911261376/scratchpad/probe/sfb/jv/'
e=json.load(open(P+sys.argv[1])); c=json.load(open(P+sys.argv[2])); off, on = sys.argv[3:5]
b=lambda xs: min(x[0] for x in xs if x[0] is not None)
rows=sorted((e[n][off], b(c[n][off]), e[n][on], b(c[n][on]), n) for n in c)
print('statements', len(rows)); lo=0
for hi in (1000,2000,4000,8000,16000,32000,10**12):
    g=[r for r in rows if lo<=r[0]<hi]
    if g: print('%6d..%-13d %3d statements: written out %8.0f -> %6.0f nodes, compile %5.0f -> %5.0f ms, saved %5.1f ms each, per 1000 nodes saved %.0f ms' % (lo,hi,len(g),st.mean(r[0] for r in g),st.mean(r[2] for r in g),st.mean(r[1] for r in g),st.mean(r[3] for r in g),st.mean(r[1]-r[3] for r in g), 1000*sum(r[1]-r[3] for r in g)/max(1,sum(r[0]-r[2] for r in g))))
    lo=hi
