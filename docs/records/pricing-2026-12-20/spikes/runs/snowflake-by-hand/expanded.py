"""expanded.py: a statement's EXPANDED SIZE -- the nodes of its answer's values and filters with every column read
replaced by the expression that defines it, down to the tables. The hypothesis (2026-12-15): Snowflake's compile time
follows this number, not the text's length.

usage: expanded.py <file.sql>...   -> prints  <expanded> <written> <file>
"""
import sys

import sqlglot
from sqlglot import exp

sys.setrecursionlimit(100000)


def sources(sel):
    out = {}
    frm = sel.args.get("from_") or sel.args.get("from")
    items = []
    if frm is not None:
        items.append(frm.this)
    for j in sel.args.get("joins") or []:
        items.append(j.this)
    for s in items:
        alias = s.alias_or_name
        if alias:
            out[alias] = s
    return out


class Sizer:
    def __init__(self, ctes):
        self.ctes = ctes
        self.memo = {}
        self.col = {}

    def children(self, node):
        for v in node.args.values():
            if isinstance(v, exp.Expression):
                yield v
            elif isinstance(v, list):
                for x in v:
                    if isinstance(x, exp.Expression):
                        yield x

    def column(self, src, name):
        """The expanded size of column `name` of source `src` (a subquery, a table or a CTE's name)."""
        key = (id(src), name)
        if key in self.col:
            return self.col[key]
        self.col[key] = 1  # a cycle guard; overwritten below
        q = None
        if isinstance(src, exp.Subquery):
            q = src.this
        elif isinstance(src, exp.Table) and src.name in self.ctes:
            q = self.ctes[src.name]
        n = 1 if q is None else self.of_query_column(q, name)
        self.col[key] = n
        return n

    def of_query_column(self, q, name):
        if isinstance(q, exp.Union):
            return self.of_query_column(q.left, name) + self.of_query_column(q.right, name)
        if isinstance(q, exp.Subquery):
            return self.of_query_column(q.this, name)
        if not isinstance(q, exp.Select):
            return 1
        for p in q.expressions:
            if p.alias_or_name == name:
                return self.size(p.this if isinstance(p, exp.Alias) else p, q)
        # by position for a union's second branch, or a star: unknown, count one
        return 1

    def size(self, node, sel):
        key = (id(node), id(sel))
        if key in self.memo:
            return self.memo[key]
        if isinstance(node, exp.Column):
            src = sources(sel).get(node.table) if node.table else None
            n = 1 if src is None else self.column(src, node.name)
        elif isinstance(node, (exp.Select, exp.Union, exp.Subquery)):
            n = self.statement(node)
        else:
            n = 1 + sum(self.size(c, sel) for c in self.children(node))
        self.memo[key] = n
        return n

    def statement(self, q):
        """A query's own expanded size: its values, its filters, its join conditions and its order."""
        if isinstance(q, exp.Subquery):
            return self.statement(q.this)
        if isinstance(q, exp.Union):
            return self.statement(q.left) + self.statement(q.right)
        if not isinstance(q, exp.Select):
            return 1
        n = 0
        for p in q.expressions:
            n += self.size(p.this if isinstance(p, exp.Alias) else p, q)
        for k in ("where", "qualify", "having"):
            c = q.args.get(k)
            if c is not None:
                n += self.size(c.this, q)
        for g in (q.args.get("group") or exp.Group()).expressions:
            n += self.size(g, q)
        o = q.args.get("order")
        if o is not None:
            for e in o.expressions:
                n += self.size(e.this, q)
        for j in q.args.get("joins") or []:
            on = j.args.get("on")
            if on is not None:
                n += self.size(on, q)
        return n


def measure(sql):
    t = sqlglot.parse_one(sql, read="snowflake")
    ctes = {}
    w = t.args.get("with_") or t.args.get("with")
    if w is not None:
        for c in w.expressions:
            ctes[c.alias] = c.this
    s = Sizer(ctes)
    written = sum(1 for _ in t.walk())
    return s.statement(t), written


if __name__ == "__main__":
    for f in sys.argv[1:]:
        try:
            e, w = measure(open(f).read())
            print(e, w, f)
        except Exception as ex:  # noqa: BLE001
            print("ERR", type(ex).__name__, str(ex)[:80], f)
