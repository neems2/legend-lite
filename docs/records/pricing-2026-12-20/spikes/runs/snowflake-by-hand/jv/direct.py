"""Write DIRECTED on every inner join whose key Snowflake would compute from two or more sources, seen through the levels it dissolves.
usage: direct.py IN_DIR OUT_DIR [names...]; prints each such join. A level it cannot dissolve (an aggregate, a window, DISTINCT, a union, LIMIT, UNPIVOT) and a common table expression read twice are one source."""
import sys, os, re, glob, sqlglot
from sqlglot import exp
sys.setrecursionlimit(100000)
def conj(e):
    if isinstance(e, exp.And): return conj(e.left) + conj(e.right)
    if isinstance(e, exp.Paren): return conj(e.this)
    return [e]
def items(s):
    fr = s.args.get('from_') or s.args.get('from')
    return ([fr.this] if fr is not None else []) + [j.this for j in s.args.get('joins') or []]
def opaque(s):
    if not isinstance(s, exp.Select): return True
    if any(s.args.get(k) for k in ('group', 'distinct', 'limit', 'having', 'qualify', 'offset')): return True
    return any(own(p) for p in s.expressions if p is not None)
def own(p):
    """an aggregate or a window of this level's own"""
    stack = [p]
    while stack:
        e = stack.pop()
        if isinstance(e, (exp.AggFunc, exp.Window)): return True
        if isinstance(e, (exp.Subquery, exp.Select)): continue
        for v in e.args.values():
            stack += [c for c in (v if isinstance(v, list) else [v]) if isinstance(c, exp.Expression)]
    return False
class A:
    def __init__(self, t):
        self.t = t; self.reads = {}
        for tb in t.find_all(exp.Table): self.reads[tb.name.upper()] = self.reads.get(tb.name.upper(), 0) + 1
        self.ctes = {c.alias.upper(): c.this for c in t.find_all(exp.CTE)}
        self.memo = {}
    def of(self, item, col, path):
        """the sources column col of a FROM item comes from"""
        al = item.alias_or_name; me = path + (al,)
        if isinstance(item, exp.Subquery):
            if item.args.get('pivots') or opaque(item.this): return {me}
            return self.level(item.this, col, me)
        if isinstance(item, exp.Table):
            q = self.ctes.get(item.name.upper())
            if q is not None and self.reads.get(item.name.upper(), 0) == 1 and not opaque(q): return self.level(q, col, me)
            return {me}
        if isinstance(item, exp.Lateral) or item.find(exp.Explode, exp.Flatten if hasattr(exp, 'Flatten') else exp.Explode) is not None: return None
        return {me}
    def level(self, s, col, path):
        key = (id(s), col.upper())
        if key in self.memo: return self.memo[key]
        got = None; stars = False
        for p in s.expressions:
            if p is None: continue
            if isinstance(p, exp.Star) or (isinstance(p, exp.Column) and isinstance(p.this, exp.Star)): stars = True; continue
            if (p.alias_or_name or '').upper() == col.upper(): got = self.expr(p.this if isinstance(p, exp.Alias) else p, s, path); break
        if got is None and stars:
            for it in items(s):
                if self.has(it, col): got = self.of(it, col, path); break
        self.memo[key] = got if got is not None else {path + ('?' + col,)}
        return self.memo[key]
    def has(self, it, col):
        q = it.this if isinstance(it, exp.Subquery) else self.ctes.get(it.name.upper()) if isinstance(it, exp.Table) else None
        if q is None: return not isinstance(it, exp.Subquery) and isinstance(it, exp.Table) and it.name.upper() not in self.ctes
        while isinstance(q, exp.Union): q = q.left
        for p in q.expressions:
            if p is None: continue
            if isinstance(p, exp.Star) or (isinstance(p, exp.Column) and isinstance(p.this, exp.Star)):
                if any(self.has(i, col) for i in items(q)): return True
            elif (p.alias_or_name or '').upper() == col.upper(): return True
        return False
    def expr(self, e, s, path):
        out = set(); by = {i.alias_or_name: i for i in items(s)}
        for c in e.find_all(exp.Column):
            if not c.table: continue
            it = by.get(c.table)
            if it is None: out.add(path + ('?' + c.table,)); continue
            if isinstance(it, (exp.Subquery, exp.Table)): got = self.of(it, c.name, path)
            else:   # a lateral: what its input comes from, itself where that is a constant
                got = set()
                for d in it.find_all(exp.Column):
                    if d.table and d.table in by and d.table != c.table: got |= self.of(by[d.table], d.name, path) or set()
                got = got or {path + (c.table,)}
            out |= got
        return out
def analyse(text):
    t = sqlglot.parse_one(text, read='snowflake'); a = A(t); found = []
    for s in t.find_all(exp.Select):
        for j in s.args.get('joins') or []:
            on = j.args.get('on')
            if on is None or (j.side or '').upper() in ('LEFT', 'RIGHT', 'FULL') or not isinstance(j.this, (exp.Subquery, exp.Table)): continue
            me = j.this.alias_or_name
            for c in conj(on):
                if not isinstance(c, exp.EQ): continue
                for x, y in ((c.left, c.right), (c.right, c.left)):
                    if {k.table for k in x.find_all(exp.Column)} == {me} and me not in {k.table for k in y.find_all(exp.Column)}:
                        src = a.expr(y, s, ())
                        if len(src) > 1: found.append((me, c.sql('snowflake')[:90], len(src)))
    return found
def direct(text, alias):
    m = re.search(r'\) AS "%s" ON ' % re.escape(alias), text)
    if m is None:
        return re.sub(r'(?<!DIRECTED )(?<!OUTER )JOIN ("[^"]+" AS "%s" ON )' % re.escape(alias), r'INNER DIRECTED JOIN \1', text, count=1)
    d, i = 0, m.start()
    while True:
        if text[i] == ')': d += 1
        elif text[i] == '(':
            d -= 1
            if d == 0: break
        i -= 1
    head = text[:i]
    assert head.endswith('JOIN '), head[-40:]
    if head.endswith('DIRECTED JOIN ') or head.endswith('OUTER JOIN '): return text
    head = head[:-6] if head.endswith('INNER JOIN ') and False else head[:-5]
    return head + 'INNER DIRECTED JOIN ' + text[i:]
if __name__ == '__main__':
    src, out, names = sys.argv[1], sys.argv[2], sys.argv[3:]
    os.makedirs(out, exist_ok=True); n = 0
    for f in sorted(glob.glob(src + '/*.sql')):
        name = os.path.basename(f)[:-4]
        if name == 'setup' or (names and name not in names): continue
        text = open(f).read(); found = analyse(text)
        for al, _, _ in dict((x[0], x) for x in found).values(): text = direct(text, al)
        open(out + '/' + name + '.sql', 'w').write(text)
        n += bool(found)
        if found: print(name, len({x[0] for x in found}), 'joins directed:', '; '.join('%s from %d' % (x[1], x[2]) for x in found)[:900])
    print('statements', n)
