import sys, glob, sqlglot
from sqlglot import exp
sys.setrecursionlimit(1000000)
n = 0
for f in sorted(glob.glob(sys.argv[1])):
    t = sqlglot.parse_one(open(f).read(), read='snowflake')
    for p in t.find_all(exp.Pivot):
        if not p.args.get('unpivot'): continue
        sub = p.parent
        inner = sub.this
        # is any subquery in the FROM chain below ordered (no limit)?
        q = inner; depth = 0; hit = None
        while isinstance(q, exp.Select):
            fr = q.args.get('from_')
            if fr is None or not isinstance(fr.this, exp.Subquery): break
            q = fr.this.this; depth += 1
            if isinstance(q, exp.Select) and q.args.get('order'):
                hit = (depth, q.args['order'].sql()[:60], bool(q.args.get('limit'))); break
        root = t.args.get('order')
        if hit: n += 1; print(f.split('/')[-1], hit, 'root order:', bool(root))
print('kept levels over an ordered one:', n)
