import sys, os, sqlglot
from sqlglot import exp
sys.setrecursionlimit(1000000)
src, out = sys.argv[1], sys.argv[2]
os.makedirs(out, exist_ok=True)
t = sqlglot.parse_one(open(src).read(), read='snowflake'); w = t.args.get('with_') or t.args.get('with')
ctes = w.expressions
for k in range(len(ctes)):
    body = ', '.join(c.sql(dialect='snowflake') for c in ctes[:k + 1])
    a = ctes[k].args['alias'].this.sql(dialect='snowflake')
    open(os.path.join(out, 'b%02d.sql' % k), 'w').write('WITH %s SELECT * FROM %s' % (body, a))
