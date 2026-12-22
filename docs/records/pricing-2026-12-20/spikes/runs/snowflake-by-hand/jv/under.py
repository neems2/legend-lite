import json
P='/tmp/claude-0/s/192911261376/scratchpad/probe/sfb/jv/'
nodes=[int(l.split()[1]) for l in open(P+'log_ts_g0.txt') if l.startswith('NODES')]
c=json.load(open(P+'ts2.json')); e=json.load(open(P+'exp_ts.json')); b=lambda xs: min(x[0] for x in xs if x[0] is not None)
idx=dict(l.rstrip('\n').split('\t') for l in open(P+'ts_g0/index.tsv'))
rows=sorted(((b(c[n]['ts'])-b(c[n]['jv/ts_100'])),nodes[int(n[2:])],e[n]['ts'],b(c[n]['ts']),b(c[n]['jv/ts_100']),n) for n in c)[::-1]
for r in rows[:45]: print('saved %5d  java %6d  sqlglot %6d  compile %5d -> %5d  %s %s' % (r[0],r[1],r[2],r[3],r[4],r[5],idx[r[5]][:70]))
