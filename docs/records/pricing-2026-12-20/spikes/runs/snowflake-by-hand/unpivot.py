"""Lite's own SQL with a computed column passed through a one-column UNPIVOT, which Snowflake does not write out through.
usage: unpivot.py in.sql out.sql <v|reads:N>
  v        the columns lite's once-per-row rule made (__v<n>)
  reads:N  every plain computed column of N nodes or more, written out, that the level above reads more than once"""
import sys, sqlglot
from sqlglot import exp
sys.setrecursionlimit(1000000)
mode = sys.argv[3]
t = sqlglot.parse_one(open(sys.argv[1]).read(), read='snowflake')
count = 0
def nodes(e): return sum(1 for _ in e.walk())
def plain(sel):
    return not (sel.args.get('group') or sel.args.get('distinct') or sel.args.get('qualify')
                or any(True for p in sel.expressions for _ in p.find_all(exp.Window, exp.AggFunc)))
sizes = {}
def written(e, src):
    s = 0
    for n in e.walk():
        s += src.get(n.name, 1) if isinstance(n, exp.Column) else 1
    return s
def visit(sel):
    """bottom up; returns {column: written-out size} after any fence"""
    global count
    src = {}
    frm = sel.args.get('from_') or sel.args.get('from')
    subs = []
    if frm is not None:
        for node in [frm.this] + [j.this for j in (sel.args.get('joins') or [])]:
            if isinstance(node, exp.Subquery) and isinstance(node.this, exp.Select):
                inner, sz = node.this, visit(node.this)
                if mode == 'v': pick = [c for c in sz if c.startswith('__v')]
                else:
                    lim = int(mode.split(':')[1]); reads = {}
                    for c in sel.find_all(exp.Column):
                        if c.find_ancestor(exp.Select) is sel: reads[c.name] = reads.get(c.name, 0) + 1
                    comp = {p.alias_or_name for p in inner.expressions if not isinstance(p.this if isinstance(p, exp.Alias) else p, (exp.Column, exp.Literal))}
                    pick = [c for c in sz if c in comp and reads.get(c, 0) > 1 and sz[c] >= lim]
                if pick and plain(inner):
                    names = [p.alias_or_name for p in inner.expressions]
                    for p in inner.expressions:
                        if p.alias_or_name in pick:
                            if isinstance(p, exp.Alias): p.set('alias', exp.to_identifier(p.alias + '__0', quoted=True))
                    body = inner.sql(dialect='snowflake')
                    seen = []
                    for k, c in enumerate(pick):
                        count += 1
                        cols = ', '.join('"%s"' % (n + '__0' if n in pick and n not in seen and n != c else n) for n in names)
                        body = 'SELECT %s FROM (%s) UNPIVOT INCLUDE NULLS ("%s" FOR "__c%d" IN ("%s__0"))' % (cols, body, c, count, c)
                        seen.append(c); sz[c] = 1
                    node.set('this', sqlglot.parse_one(body, read='snowflake'))
                src.update(sz)
    out = {}
    for p in sel.expressions:
        v = p.this if isinstance(p, exp.Alias) else p
        out[p.alias_or_name] = written(v, src)
    return out
top = visit(t)
s = t.sql(dialect='snowflake')
open(sys.argv[2], 'w').write(s)
print('%-46s %2d fences, %6d chars, the top level written out: %d nodes' % (sys.argv[2].split('/')[-1], count, len(s), sum(top.values())))
