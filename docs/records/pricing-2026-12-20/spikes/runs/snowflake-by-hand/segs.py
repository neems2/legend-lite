"""Where a statement's written-out size is: one line a level, its columns' written-out sizes with every UNPIVOT a stop."""
import sys, sqlglot
from sqlglot import exp
sys.setrecursionlimit(1000000)
t = sqlglot.parse_one(open(sys.argv[1]).read(), read='snowflake')
refs = {}
for x in t.find_all(exp.Table): refs[x.name] = refs.get(x.name, 0) + 1
def size(e, src):
    s = 0
    for n in e.walk(): s += src.get((n.table, n.name), src.get(('', n.name), 1)) if isinstance(n, exp.Column) else 1
    return s
def visit(q, ctes, d, name):
    w = q.args.get('with_') or q.args.get('with')
    if w is not None:
        ctes = dict(ctes)
        for c in w.expressions:
            sz = visit(c.this, ctes, d + 1, 'CTE ' + c.alias + ' read %d' % refs.get(c.alias, 0))
            ctes[c.alias] = {k: (1 if refs.get(c.alias, 0) > 1 else v) for k, v in sz.items()}
    if isinstance(q, exp.Subquery): return visit(q.this, ctes, d, name)
    if isinstance(q, exp.SetOperation):
        a, b = visit(q.left, ctes, d + 1, name + ' left'), visit(q.right, ctes, d + 1, name + ' right')
        return {k: x + y for (k, x), y in zip(a.items(), list(b.values()))}
    frm = q.args.get('from_') or q.args.get('from'); src = {}; stop = False
    for node in ([frm.this] if frm is not None else []) + [j.this for j in (q.args.get('joins') or [])]:
        a = node.alias_or_name
        if isinstance(node, exp.Subquery):
            sz = visit(node.this, ctes, d + 1, a or '(u)')
            if node.args.get('pivots'): stop = True; sz = {k: 1 for k in sz}
        elif isinstance(node, exp.Table) and node.name in ctes: sz = ctes[node.name]
        else: continue
        for c, v in sz.items(): src[(a, c)] = v; src.setdefault(('', c), v)
    out = {p.alias_or_name: size(p.this if isinstance(p, exp.Alias) else p, src) for p in q.expressions}
    wh = size(q.args['where'].this, src) if q.args.get('where') else 0
    big = sorted(((v, k) for k, v in out.items() if v > 20), reverse=True)[:7]
    if sum(out.values()) + wh > 40: print('  ' * d + name, 'total', sum(out.values()), 'where', wh, 'over a stop' if stop else '', 'windows %d' % sum(1 for p in q.expressions for _ in p.find_all(exp.Window)), big)
    return out
visit(t, {}, 0, 'top')
