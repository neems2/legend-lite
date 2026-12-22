"""The nodes Snowflake writes out for each statement of a folder: every level's columns written into their reader, through all levels."""
import sys, glob, json, os, sqlglot
from sqlglot import exp
sys.setrecursionlimit(1000000)
def expr_size(e, sources):
    if e is None: return 0
    if isinstance(e, exp.Column):
        return sources.get(e.table.upper(), {}).get(e.name.upper(), 1)
    if isinstance(e, (exp.Subquery, exp.Select, exp.Union)): 
        return 1
    n = 1
    for v in e.args.values():
        for c in (v if isinstance(v, list) else [v]):
            if isinstance(c, exp.Expression) and not isinstance(c, exp.Identifier): n += expr_size(c, sources)
    return min(n, 1 << 40)
class St:
    def __init__(self): self.total = 0
    def query(self, q, ctes):
        ctes = dict(ctes)
        w = q.args.get('with_') or q.args.get('with')
        if w is not None:
            for c in w.expressions:
                self.n = 0
                cols = self.query(c.this, ctes)
                reads = self.reads.get(c.alias.upper(), 0)
                ctes[c.alias.upper()] = cols if reads <= 1 else {k: 1 for k in cols}
        if isinstance(q, exp.Union):
            a = self.query(q.left, ctes); b = self.query(q.right, ctes)
            return {k: min(1 << 40, x + y) for (k, x), y in zip(a.items(), list(b.values()) + [0] * len(a))}
        if isinstance(q, exp.Subquery): return self.query(q.this, ctes)
        src = {}
        fr = q.args.get('from_') or q.args.get('from')
        items = ([fr.this] if fr is not None else []) + [j.this for j in q.args.get('joins') or []]
        for it in items:
            al = (it.alias_or_name or '').upper()
            if isinstance(it, exp.Subquery):
                cols = self.query(it.this, ctes)
                piv = it.args.get('pivots')
                src[(piv[0].alias if piv else al).upper()] = {k: 1 for k in cols} if piv else cols
            elif isinstance(it, exp.Table) and it.name.upper() in ctes:
                src[al] = ctes[it.name.upper()]
        out = {}
        for p in [p for p in q.expressions if p is not None]:
            if isinstance(p, exp.Star) or (isinstance(p, exp.Column) and isinstance(p.this, exp.Star)):
                for c in src.values(): out.update(c)
                continue
            e = p.this if isinstance(p, (exp.Alias, exp.PropertyEQ)) else p
            out[(p.alias_or_name or '').upper()] = expr_size(e, src)
        for k in ('where', 'qualify', 'having', 'group', 'order'):
            if q.args.get(k) is not None: self.total += expr_size(q.args[k], src)
        for j in q.args.get('joins') or []:
            if j.args.get('on') is not None: self.total += expr_size(j.args['on'], src)
        return out
def size(text):
    t = sqlglot.parse_one(text, read='snowflake')
    s = St(); s.reads = {}
    for tb in t.find_all(exp.Table): s.reads[tb.name.upper()] = s.reads.get(tb.name.upper(), 0) + 1
    cols = s.query(t, {})
    return s.total + sum(cols.values())
if __name__ == '__main__':
    out = {}
    for d in sys.argv[2:]:
        for f in sorted(glob.glob(d + '/*.sql')):
            n = os.path.basename(f)[:-4]
            if n == 'setup': continue
            out.setdefault(n, {})[d] = size(open(f).read())
    json.dump(out, open(sys.argv[1], 'w'))
