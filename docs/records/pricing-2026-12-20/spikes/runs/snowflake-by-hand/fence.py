"""Lite's own SQL (checks in or out) with the levels its once-per-row rule made written through a one-row FLATTEN: in each
subselect, every projected expression named __v<n> becomes an element of a typed array of one that FLATTEN opens.
usage: fence.py in.sql out.sql [all]   (all: every computed column of every level under the top)"""
import sys, sqlglot
from sqlglot import exp
sys.setrecursionlimit(1000000)
t = sqlglot.parse_one(open(sys.argv[1]).read(), read='snowflake')
every = len(sys.argv) > 3
n = 0
for sel in list(t.find_all(exp.Select)):
    if sel is t: continue
    if sel.args.get('group') or any(True for p in sel.expressions for _ in p.find_all(exp.Window)) or any(True for p in sel.expressions for _ in p.find_all(exp.AggFunc)): continue
    out = []
    for p in sel.expressions:
        name = p.alias_or_name; v = p.this if isinstance(p, exp.Alias) else p
        if isinstance(v, (exp.Column, exp.Literal)) or not (every or name.startswith('__v')):
            out.append(p); continue
        n += 1; a = '__f%d' % n
        j = sqlglot.parse_one('SELECT 1 FROM x CROSS JOIN LATERAL FLATTEN(INPUT => ARRAY_CONSTRUCT(1)::ARRAY(DOUBLE), OUTER => TRUE) AS "%s"' % a, read='snowflake').args['joins'][0]
        lit = [l for l in j.find_all(exp.Literal)][0]
        if every and name in ('n', 'm', 'x'):
            j = sqlglot.parse_one('SELECT 1 FROM x CROSS JOIN LATERAL FLATTEN(INPUT => ARRAY_CONSTRUCT(1)::ARRAY(BIGINT), OUTER => TRUE) AS "%s"' % a, read='snowflake').args['joins'][0]
            lit = [l for l in j.find_all(exp.Literal)][0]
        lit.replace(v.copy())
        sel.append('joins', j)
        out.append(sqlglot.parse_one('SELECT "%s".VALUE AS "%s"' % (a, name), read='snowflake').expressions[0])
    sel.set('expressions', out)
s = t.sql(dialect='snowflake')
open(sys.argv[2], 'w').write(s)
print(sys.argv[2].split('/')[-1], 'fences:', n, 'chars', len(s))
