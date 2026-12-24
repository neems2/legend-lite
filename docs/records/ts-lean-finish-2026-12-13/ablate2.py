"""ablate2.py <mode> <in.sql> <out.sql>: today's SQL with one thing taken out, for timing only.
none | checks | filter (the outermost select's IS NOT NULL conjuncts, in its WHERE and its QUALIFY) | both"""
import sys
sys.path.insert(0, __import__('os').path.dirname(__import__('os').path.abspath(__file__)))
import sqlglot
from sqlglot import exp
import ablate

def is_filter(c):
    return isinstance(c, exp.Not) and isinstance(c.this, exp.Is) and isinstance(c.this.expression, exp.Null)

def drop(sel, key, cls):
    w = sel.args.get(key)
    if w is None: return 0
    conj = list(w.this.flatten()) if isinstance(w.this, exp.And) else [w.this]
    rest = [c for c in conj if not is_filter(c)]
    if len(rest) == len(conj): return 0
    if not rest: sel.set(key, None)
    else:
        cond = rest[0]
        for c in rest[1:]: cond = exp.and_(cond, c)
        sel.set(key, cls(this=cond))
    return len(conj) - len(rest)

mode, src, dst = sys.argv[1:4]
t = sqlglot.parse_one(open(src).read(), read="snowflake")
n = 0
if mode in ("checks", "both"):
    t = ablate.strip(t, {"order", "meet", "libother", "guard"})
if mode in ("order", "meet", "guard", "libother"):
    t = ablate.strip(t, {mode})
if mode in ("filter", "both"):
    sel = t if isinstance(t, exp.Select) else t.find(exp.Select)
    n = drop(sel, "where", exp.Where) + drop(sel, "qualify", exp.Qualify)
# a QUALIFY left with no window function (its check was the window): Snowflake refuses it; it is a WHERE there
for q in list(t.find_all(exp.Select)):
    ql = q.args.get("qualify")
    if ql is None:
        continue
    own = [e for e in q.expressions] + [ql.this]
    def has_window(e):
        for w in e.find_all(exp.Window):
            anc = w.find_ancestor(exp.Select)
            if anc is q:
                return True
        return False
    if any(has_window(e) for e in own):
        continue
    w = q.args.get("where")
    cond = ql.this if w is None else exp.and_(w.this, ql.this)
    q.set("qualify", None)
    q.set("where", exp.Where(this=cond))
open(dst, "w").write(t.sql(dialect="snowflake"))
print(src.split('/')[-1], mode, "filters dropped", n)
