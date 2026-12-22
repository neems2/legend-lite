"""Which shapes of a recursive step over its own rows Snowflake accepts."""
import sys, re, time
sys.argv = ['x', '1', '60', '1']
g = {}; exec(open('/tmp/claude-0/s/192911261376/scratchpad/probe/sfb/bench.py').read().rsplit('main()', 1)[0], g)
con = g['connect'](); cur = con.cursor()
A = 'SELECT 1 AS trade, 10 AS i, u.VALUE::INT AS l, u.VALUE::DOUBLE AS v FROM TABLE(FLATTEN(INPUT => ARRAY_GENERATE_RANGE(0, 5))) u'
W = 'LAG(w.v) OVER (PARTITION BY w.trade ORDER BY w.l)'
end = ' SELECT COUNT(*), SUM(v) FROM w WHERE i = 0'
cases = {
 'filter in the step\'s own WHERE': f'WITH RECURSIVE w AS ({A} UNION ALL SELECT w.trade, w.i - 2, w.l, w.v + 1 FROM w WHERE w.i > 0){end}',
 'filter in a derived table': f'WITH RECURSIVE w AS ({A} UNION ALL SELECT t.trade, t.i - 2, t.l, t.v + 1 FROM (SELECT * FROM w WHERE w.i > 0) t){end}',
 'a derived table, no filter': f'WITH RECURSIVE w AS ({A} UNION ALL SELECT t.trade, t.i - 2, t.l, t.v + 1 FROM (SELECT w.trade, w.i, w.l, w.v FROM w) t WHERE t.i > 0){end}',
 'window in the step, own WHERE': f'WITH RECURSIVE w AS ({A} UNION ALL SELECT w.trade, w.i - 2, w.l, w.v + COALESCE({W}, 0) FROM w WHERE w.i > 0){end}',
 'window in a derived table, WHERE outside': f'WITH RECURSIVE w AS ({A} UNION ALL SELECT t.trade, t.i - 2, t.l, t.v + COALESCE(t.dn, 0) FROM (SELECT w.trade, w.i, w.l, w.v, {W} AS dn FROM w) t WHERE t.i > 0){end}',
 'window in a derived table, WHERE inside': f'WITH RECURSIVE w AS ({A} UNION ALL SELECT t.trade, t.i - 2, t.l, t.v + COALESCE(t.dn, 0) FROM (SELECT w.trade, w.i, w.l, w.v, {W} AS dn FROM w WHERE w.i > 0) t){end}',
 'window read twice through a lateral column': f'WITH RECURSIVE w AS ({A} UNION ALL SELECT w.trade, w.i - 2, w.l, w.v + COALESCE({W}, 0) * 2 + COALESCE({W}, 0) FROM w WHERE w.i > 0){end}',
 'joined to a one-row table on the cap': f'WITH RECURSIVE w AS ({A} UNION ALL SELECT w.trade, w.i - 2, w.l, w.v + COALESCE({W}, 0) FROM w JOIN (SELECT 1 AS one) o ON w.i > 0){end}',
 'joined rows, grouped': f'WITH RECURSIVE w AS ({A} UNION ALL SELECT w.trade, w.i - 2, w.l, SUM(w.v) FROM w WHERE w.i > 0 GROUP BY 1, 2, 3){end}',
}
for n, q in cases.items():
    t = time.time()
    try: cur.execute(q); print('%-44s ok   %s %.1f s' % (n, cur.fetchall()[0], time.time() - t))
    except Exception as x: print('%-44s NO   %s' % (n, re.sub(r'\s+', ' ', str(x))[:150]))
con.close()
