"""Lite's own SQL with every check out (a CASE arm that raises LG#n), nothing else changed. usage: strip.py in.sql out.sql [kinds]"""
import sys, sqlglot
from sqlglot import exp
sys.setrecursionlimit(1000000)
def raises(n):
    return isinstance(n, exp.Cast) and any(isinstance(l, exp.Literal) and 'LG#' in str(l.this) for l in n.find_all(exp.Literal)) and not any(True for _ in n.find_all(exp.Column))
def strip(tree):
    n = 0
    def f(node):
        nonlocal n
        if isinstance(node, exp.Case) and node.args.get('this') is None:
            keep = [i for i in node.args['ifs'] if not raises(i.args['true'])]
            gone = len(node.args['ifs']) - len(keep)
            if gone:
                n += gone
                if not keep:
                    d = node.args.get('default')
                    return exp.Paren(this=d) if not isinstance(d, (exp.Column, exp.Func, exp.Paren, exp.Literal)) else d
                node.set('ifs', keep)
        return node
    while True:
        before = n
        tree = tree.transform(f, copy=False)
        if n == before: return tree, n
t = sqlglot.parse_one(open(sys.argv[1]).read(), read='snowflake')
t, n = strip(t)
s = t.sql(dialect='snowflake')
open(sys.argv[2], 'w').write(s)
print(sys.argv[2].split('/')[-1], 'checks out:', n, 'left:', s.count('LG#'), 'chars', len(s))
