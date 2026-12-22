import sys, sqlglot
from sqlglot import exp
sys.setrecursionlimit(1000000)
def kept(f):
    t = sqlglot.parse_one(open(f).read(), read='snowflake')
    out = []
    for p in t.find_all(exp.Pivot):
        if p.args.get('unpivot'):
            sub = p.parent
            cte = p.find_ancestor(exp.CTE)
            inner = sub.this
            out.append((cte.alias if cte else 'body', p.alias or sub.alias, type(inner).__name__, len(inner.sql()), [c.alias_or_name for c in (inner.expressions if isinstance(inner, exp.Select) else [])][:12]))
    return out
for f in sys.argv[1:]:
    print(f)
    for k in kept(f): print('   ', k)
