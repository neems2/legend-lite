"""ablate.py <mode> <in.sql> <out.sql>: lite's Snowflake SQL with one kind of construct taken out, for timing only (the
answers differ). Modes:
  order     the library's order checks (D8: 'a word that reads its line in order', 'last(x) or first(x) under SAMPLE BY')
  meet      the library's meeting checks (D1: 'two lines meet where both have several rows', 'a basket or a weighted sum')
  libother  the library's other checks (a ramp longer than its line, ...)
  guard     the product's own guards (division by zero, a root's sign, a log's domain, ...: the '\\x1cLG#n' raises)
  checks    all of the above
  filter    the answer's own NOT x IS NULL conjuncts at the outermost select
  where     the order checks moved from the values into the WHERE of the select whose projection held them
"""
import re
import sys

import sqlglot
from sqlglot import exp

ORDER = ("a word that reads its line in order", "last(x) or first(x) under SAMPLE BY")
MEET = ("two lines meet where both have several rows", "a basket or a weighted sum")


def kind(raise_sql):
    if "CHR(31)" not in raise_sql:
        return None
    if any(m in raise_sql for m in ORDER):
        return "order"
    if any(m in raise_sql for m in MEET):
        return "meet"
    if "LG#" in raise_sql:
        return "guard"
    return "libother"


def raise_kind(e):
    """The kind of e when e is itself a raise (a CAST of the marked text), else None."""
    if isinstance(e, exp.Paren):
        e = e.this
    if isinstance(e, exp.Cast) and "CHR(31)" in e.this.sql(dialect="snowflake"):
        return kind(e.sql(dialect="snowflake"))
    return None


def strip(t, kinds):
    def tr(n):
        if not isinstance(n, exp.Case):
            return n
        ifs = list(n.args.get("ifs") or [])
        default = n.args.get("default")
        kept = [w for w in ifs if raise_kind(w.args["true"]) not in kinds]
        if len(kept) == len(ifs):
            return n
        if not kept:
            return default.copy() if default is not None else exp.Null()
        out = n.copy()
        out.set("ifs", [w.copy() for w in kept])
        return out

    def fold(n):
        # CASE WHEN TRUE THEN x [ELSE ..] END -> x
        if isinstance(n, exp.Case):
            ifs = n.args.get("ifs") or []
            if ifs and isinstance(ifs[0].this, exp.Boolean) and ifs[0].this.this is True:
                return ifs[0].args["true"].copy()
        return n

    # a replaced node's subtree is not visited again by transform: repeat to a fixpoint
    for _ in range(20):
        before = t.sql(dialect="snowflake")
        t = t.transform(tr).transform(fold)
        if t.sql(dialect="snowflake") == before:
            break
    return t


def no_filter(t):
    sel = t if isinstance(t, exp.Select) else t.find(exp.Select)
    w = sel.args.get("where")
    if w is None:
        return t
    conj = list(w.this.flatten()) if isinstance(w.this, exp.And) else [w.this]

    def is_filter(c):
        return isinstance(c, exp.Not) and isinstance(c.this, exp.Is) and isinstance(c.this.expression, exp.Null)

    rest = [c for c in conj if not is_filter(c)]
    if len(rest) == len(conj):
        return t
    if not rest:
        sel.set("where", None)
    else:
        cond = rest[0]
        for c in rest[1:]:
            cond = exp.and_(cond, c)
        sel.set("where", exp.Where(this=cond))
    return t


def move_order(t):
    def is_check(c):
        if not isinstance(c, exp.Case):
            return False
        ifs = c.args.get("ifs") or []
        d = c.args.get("default")
        return (len(ifs) == 1 and raise_kind(ifs[0].args["true"]) == "order" and isinstance(d, exp.Boolean)
                and d.this is True and ifs[0].this.find(exp.Window) is None)

    for sel in list(t.find_all(exp.Select)):
        checks = []

        def tr(n):
            if isinstance(n, exp.Case):
                ifs = n.args.get("ifs") or []
                d = n.args.get("default")
                if len(ifs) == 1 and is_check(ifs[0].this) and (d is None or isinstance(d, exp.Null)):
                    k = ifs[0].this.sql(dialect="snowflake")
                    if k not in [c.sql(dialect="snowflake") for c in checks]:
                        checks.append(ifs[0].this.copy())
                    return ifs[0].args["true"].copy()
            return n

        new = [p.transform(lambda n: n if (isinstance(n, exp.Select) and n is not sel) else tr(n))
               for p in sel.expressions]
        if checks:
            sel.set("expressions", new)
            w = sel.args.get("where")
            cond = w.this if w is not None else None
            for c in checks:
                cond = c if cond is None else exp.and_(cond, c)
            sel.set("where", exp.Where(this=cond))
    return t


def main():
    mode, src, dst = sys.argv[1], sys.argv[2], sys.argv[3]
    t = sqlglot.parse_one(open(src).read(), read="snowflake")
    if mode == "none":
        pass
    elif mode in ("order", "meet", "libother", "guard"):
        t = strip(t, {mode})
    elif mode == "checks":
        t = strip(t, {"order", "meet", "libother", "guard"})
    elif mode == "filter":
        t = no_filter(t)
    elif mode == "where":
        t = move_order(t)
    else:
        raise SystemExit("unknown mode " + mode)
    out = t.sql(dialect="snowflake")
    open(dst, "w").write(out)
    left = len(re.findall(r"CHR\(31\)", out))
    print(f"{src.split('/')[-1]} {mode}: raises left {left}")


if __name__ == "__main__":
    main()
