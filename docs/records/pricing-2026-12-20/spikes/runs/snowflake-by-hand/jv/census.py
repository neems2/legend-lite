"""census.py DIR...: for each UNPIVOT level, the joins above it that could filter its rows by a plain table column passing through it"""
import sys, os, collections
import sqlglot
from sqlglot import exp
sys.setrecursionlimit(100000)

def alias(src):
    for p in reversed(src.args.get('pivots') or []):
        if p.alias: return p.alias
    return src.alias_or_name

def sources(sel):
    """[(alias, node, kind)] in the order written; kind of the join that brings it"""
    out = []
    f = sel.args.get('from_') or sel.args.get('from')
    if f is not None:
        out.append((alias(f.this), f.this, 'FROM', None))
    for j in sel.args.get('joins') or []:
        side = (j.args.get('side') or '').upper(); kind = (j.args.get('kind') or '').upper(); method = (j.args.get('method') or '').upper()
        k = method or side or kind or 'INNER'
        if isinstance(j.this, exp.Lateral) or j.find(exp.Lateral) is not None and isinstance(j.this, exp.Lateral): k = 'LATERAL'
        out.append((alias(j.this), j.this, k, j.args.get('on')))
    for l in sel.args.get('laterals') or []:
        out.append((alias(l), l, 'LATERAL', None))
    return out

def equalities(cond):
    if cond is None: return
    for e in cond.flatten() if isinstance(cond, exp.And) else [cond]:
        e = e.unnest()
        if isinstance(e, exp.EQ): yield e.left.unnest(), e.right.unnest()

class Doc:
    def __init__(self, text):
        self.root = sqlglot.parse_one(text, read='snowflake')
        self.ctes = {}
        for c in self.root.find_all(exp.CTE): self.ctes[c.alias.upper()] = c.this
    def body(self, node):
        """the selects a source stands for, and whether it is walled"""
        walled = bool(node.args.get('pivots')) if isinstance(node, (exp.Subquery, exp.Table)) else False
        if isinstance(node, exp.Table) and node.name.upper() in self.ctes and not node.args.get('db'):
            b = self.ctes[node.name.upper()]
        elif isinstance(node, exp.Subquery): b = node.this
        else: return walled, None
        return walled, b
    def branches(self, b, seen=()):
        if isinstance(b, exp.Subquery): return self.branches(b.this, seen)
        if isinstance(b, exp.SetOperation): return self.branches(b.left, seen) + self.branches(b.right, seen)
        return [b] if isinstance(b, exp.Select) else []
    def trace(self, sel, col, depth=0, walls=()):
        """follow a column reference down to a base table's column: the walls passed on the way, or None if computed"""
        if not hasattr(self, 'memo'): self.memo = {}
        key = (id(sel), col.table, col.name)
        if key not in self.memo:
            self.memo[key] = []
            self.memo[key] = list(dict.fromkeys(self.trace1(sel, col, depth, ())))
        return [(walls + w, t) for w, t in self.memo[key]]
    def trace1(self, sel, col, depth=0, walls=()):
        if depth > 400: return []
        t = col.table; name = col.name
        srcs = sources(sel)
        pick = [s for s in srcs if s[0] == t] if t else srcs
        found = []
        for a, node, kind, on in pick:
            if isinstance(node, exp.Table) and self.body(node)[1] is None:
                found.append((walls, node.sql('snowflake')[:60] + '.' + name)); continue
            walled, b = self.body(node)
            if b is None: continue
            w = walls + ((id(node), a),) if walled else walls
            for s in self.branches(b):
                for p in s.expressions:
                    if p.alias_or_name == name:
                        e = p.unalias().unnest()
                        while isinstance(e, exp.Cast): e = e.this.unnest()
                        if isinstance(e, exp.Column): found += self.trace(s, e, depth + 1, w)
                        else: found.append((w, None))
        return found

def main(d):
    tot = collections.Counter(); lines = []
    for f in sorted(os.listdir(d)):
        if not f.endswith('.sql') or f == 'setup.sql': continue
        text = open(os.path.join(d, f)).read().strip().rstrip(';')
        try: doc = Doc(text)
        except Exception as x:
            lines.append(f'{f}: cannot parse {str(x)[:100]!r}'); tot['unparsed'] += 1; continue
        walls = [n for n in doc.root.walk() if isinstance(n, (exp.Subquery, exp.Table)) and n.args.get('pivots')]
        tot['statements'] += 1
        if not walls: continue
        tot['statements with walls'] += 1; tot['walls'] += len(walls)
        hit = collections.OrderedDict()
        for sel in doc.root.find_all(exp.Select):
            srcs = sources(sel); names = [s[0] for s in srcs]
            conds = [(k, on, i) for i, (a, n, k, on) in enumerate(srcs) if on is not None]
            if sel.args.get('where') is not None and len(srcs) > 1: conds.append(('WHERE', sel.args['where'].this, None))
            for k, on, i in conds:
                for l, r in equalities(on):
                    for side, other in ((l, r), (r, l)):
                        if not isinstance(side, exp.Column) or not list(other.find_all(exp.Column)): continue
                        a = side.table
                        if a not in names: continue
                        here = names.index(a)
                        right = i is not None and here == i
                        # which side a join filters: INNER both, LEFT its right side, RIGHT its left side
                        filters = k in ('INNER', 'WHERE', 'CROSS') or (k == 'LEFT' and right) or (k == 'RIGHT' and not right) or (k == 'ASOF' and right)
                        for ws, table in doc.trace(sel, side):
                            if ws and table is not None:
                                hit.setdefault((k if filters else k + ' (kept side)', side.sql('snowflake'), table, other.sql('snowflake')[:60], len(ws)), 0)
                                hit[(k if filters else k + ' (kept side)', side.sql('snowflake'), table, other.sql('snowflake')[:60], len(ws))] += 1
        bad = [h for h in hit if '(kept' not in h[0]]
        if bad: tot['statements with a filtering join over a wall'] += 1
        lines.append(f'{f}: {len(walls)} walls; ' + ('; '.join(f'{k} {s} <- {t} = {o} through {w}' for k, s, t, o, w in list(bad)[:6]) if bad else 'no join above filters through one') + (f' (+{len(bad)-6})' if len(bad) > 6 else ''))
    print('==', d, dict(tot))
    for l in lines: print('  ', l)
for d in sys.argv[1:]: main(d)
