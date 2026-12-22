"""keys.py DIR...: every join that could filter a side holding a wall: its key and what the key is, traced down to the wall"""
import sys, os, collections
exec(open(os.path.join(os.path.dirname(os.path.abspath(sys.argv[0])), 'joins.py')).read().rsplit('for d in sys.argv[1:]', 1)[0])
def pairs(cond):
    if cond is None: return
    for e in cond.flatten() if isinstance(cond, exp.And) else [cond]:
        e = e.unnest()
        if isinstance(e, (exp.EQ, exp.NullSafeEQ)): yield e.left.unnest(), e.right.unnest(), type(e).__name__
        elif isinstance(e, (exp.GT, exp.GTE, exp.LT, exp.LTE)): yield e.left.unnest(), e.right.unnest(), type(e).__name__
def origin(doc, sel, col, depth=0):
    """what the column is where it stops being a plain reference: ('table', name) or ('computed', text)"""
    m = doc.__dict__.setdefault('org', {}); key = (id(sel), col.table, col.name)
    if key in m: return m[key]
    m[key] = set(); out = set(); srcs = sources(sel)
    for a, node, kind, on in [s for s in srcs if s[0] == col.table] or srcs:
        walled, b = doc.body(node)
        if b is None:
            if isinstance(node, exp.Table): out.add((False, 'table ' + node.name + '.' + col.name))
            continue
        for s in doc.branches(b):
            for p in s.expressions:
                if p.alias_or_name == col.name:
                    e = p.unalias().unnest()
                    if isinstance(e, exp.Column): out |= {(w or walled, o) for w, o in origin(doc, s, e, depth + 1)}
                    else: out.add((walled, 'computed ' + e.sql('snowflake')[:90]))
    m[key] = out
    return out
for d in sys.argv[1:]:
    print('==', d)
    seen = collections.Counter()
    for f in sorted(os.listdir(d)):
        if not f.endswith('.sql') or f == 'setup.sql': continue
        doc = Doc(open(os.path.join(d, f)).read().strip().rstrip(';'))
        for sel in doc.root.find_all(exp.Select):
            srcs = sources(sel); names = [s[0] for s in srcs]
            for i, (a, n, k, on) in enumerate(srcs):
                if i == 0 or k == 'LATERAL': continue
                sides = {names[j]: j < i for j in range(i + 1)}
                for l, r, op in pairs(on):
                    for x, y in ((l, r), (r, l)):
                        if not isinstance(x, exp.Column) or x.table not in sides or not holds(doc, srcs[names.index(x.table)][1]): continue
                        left = sides[x.table]
                        if k == 'LEFT' and left: continue
                        for w, o in origin(doc, sel, x):
                            if w: seen[(f, k, op, o[:110])] += 1
    for (f, k, op, o), c in sorted(seen.items()): print(f'   {f:28} {c:3} x {k} {op}: {o}')
