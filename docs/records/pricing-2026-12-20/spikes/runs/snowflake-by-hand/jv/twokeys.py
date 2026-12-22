"""Joins whose equality reads two or more tables on one side: twokeys.py DIR..."""
import sys, glob, os, sqlglot
from sqlglot import exp
sys.setrecursionlimit(100000)
def conj(e):
    if isinstance(e, exp.And): return conj(e.left) + conj(e.right)
    if isinstance(e, exp.Paren): return conj(e.this)
    return [e]
def tabs(e): return {c.table for c in e.find_all(exp.Column) if c.table}
for d in sys.argv[1:]:
    n = 0
    for f in sorted(glob.glob(d + '/*.sql')):
        name = os.path.basename(f)[:-4]
        if name == 'setup': continue
        t = sqlglot.parse_one(open(f).read(), read='snowflake')
        out = []; joins = 0; noeq = 0
        for j in t.find_all(exp.Join):
            on = j.args.get('on')
            if on is None: continue
            joins += 1
            eqs = [c for c in conj(on) if isinstance(c, exp.EQ)]
            me = j.this.alias_or_name
            good = [c for c in eqs if (tabs(c.left) == {me} and me not in tabs(c.right)) or (tabs(c.right) == {me} and me not in tabs(c.left))]
            if not good: noeq += 1; out.append('no equality: ' + on.sql('snowflake')[:150]); continue
            if all(len(tabs(c.left) | tabs(c.right)) > 2 for c in good): out.append('two tables: ' + ' AND '.join(c.sql('snowflake') for c in good)[:150])
        n += bool(out)
        if out: print(name, joins, 'joins;', ' || '.join(out))
    print(d, 'statements with such a join:', n)
