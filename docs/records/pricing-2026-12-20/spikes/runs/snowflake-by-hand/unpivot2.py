"""Any statement of lite's for Snowflake: a column of N nodes or more (written out) that the level above reads more than
once goes through a one-column UNPIVOT. usage: unpivot2.py N out_dir in.sql..."""
import sys, os, sqlglot
from sqlglot import exp
sys.setrecursionlimit(1000000)
LIM = int(sys.argv[1]); OUT = sys.argv[2]
class Fencer:
    def __init__(self, tree):
        self.t = tree; self.count = 0; self.refs = {}
        for x in tree.find_all(exp.Table): self.refs[x.name] = self.refs.get(x.name, 0) + 1
    def size(self, e, src):
        s = 0
        for n in e.walk():
            if isinstance(n, exp.Column): s += src.get((n.table, n.name), src.get(('', n.name), 1))
            else: s += 1
        return s
    def fence(self, node, names, pick, alias=None):
        inner = node.this if isinstance(node, exp.Subquery) else node
        body = 'SELECT %s FROM (%s) AS "__s"' % (', '.join('"__s"."%s" AS "%s"' % (n, n + '__0' if n in pick else n) for n in names), inner.sql(dialect='snowflake'))
        done = set()
        for c in pick:
            self.count += 1
            cols = ', '.join('"%s"' % (n + '__0' if n in pick and n not in done and n != c else n) for n in names)
            body = 'SELECT %s FROM (%s) UNPIVOT INCLUDE NULLS ("%s" FOR "__c%d" IN ("%s__0"))' % (cols, body, c, self.count, c); done.add(c)
        node.set('this', sqlglot.parse_one(body, read='snowflake'))
    def visit(self, q, ctes):
        w = q.args.get('with_') or q.args.get('with')
        if w is not None:
            ctes = dict(ctes)
            for c in w.expressions:
                sz = self.visit(c.this, ctes)
                ctes[c.alias] = {k: (1 if self.refs.get(c.alias, 0) > 1 else v) for k, v in sz.items()}
        if isinstance(q, exp.Subquery): return self.visit(q.this, ctes)
        if isinstance(q, exp.SetOperation):
            a, b = self.visit(q.left, ctes), self.visit(q.right, ctes)
            return {k: x + y for (k, x), y in zip(a.items(), list(b.values()))}
        reads = {}
        for c in q.find_all(exp.Column):
            if c.find_ancestor(exp.Select) is q: reads[(c.table, c.name)] = reads.get((c.table, c.name), 0) + 1
        frm = q.args.get('from_') or q.args.get('from'); src = {}
        for node in ([frm.this] if frm is not None else []) + [j.this for j in (q.args.get('joins') or [])]:
            alias = node.alias_or_name
            if isinstance(node, exp.Subquery):
                sz = self.visit(node.this, ctes)
                pick = [] if '*' in sz else [c for c in sz if reads.get((alias, c), 0) > 1 and sz[c] >= LIM]
                if pick:
                    self.fence(node, list(sz), pick)
                    for c in pick: sz[c] = 1
            elif isinstance(node, exp.Table) and node.name in ctes: sz = ctes[node.name]
            else: continue
            for c, v in sz.items(): src[(alias, c)] = v
        for sub in [s for s in q.find_all(exp.Subquery, exp.Exists, exp.In) if s.find_ancestor(exp.Select) is q]:
            inner = sub.this if not isinstance(sub, exp.In) else sub.args.get('query')
            if isinstance(inner, (exp.Select, exp.SetOperation)) and sub.parent is not frm and not isinstance(sub.parent, (exp.From, exp.Join)): self.visit(inner, ctes)
        return {p.alias_or_name: self.size(p.this if isinstance(p, exp.Alias) else p, src) for p in q.expressions}
if __name__ == '__main__':
    os.makedirs(OUT, exist_ok=True)
    for f in sys.argv[3:]:
        t = sqlglot.parse_one(open(f).read(), read='snowflake'); z = Fencer(t)
        try: top = z.visit(t, {})
        except Exception as x: print('ERR', os.path.basename(f), type(x).__name__, str(x)[:200]); continue
        open(os.path.join(OUT, os.path.basename(f)), 'w').write(t.sql(dialect='snowflake') if z.count else open(f).read())
        print('%-12s %3d fences  top %d' % (os.path.basename(f), z.count, sum(top.values())))
