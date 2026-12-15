"""lgcensus.py <dir>: the product's own guards (LG#n raises) in each Snowflake statement, split by whether the
tested condition reads a column (data) or only literals (constant)."""
import sys, glob, os, collections
import sqlglot
from sqlglot import exp
d = sys.argv[1]
tot = collections.Counter(); per = {}
shapes = collections.Counter()
for f in sorted(glob.glob(os.path.join(d, 'snowflake__*.sql'))):
    try:
        t = sqlglot.parse_one(open(f).read(), read='snowflake')
    except Exception as e:
        print('parse error', f, e); continue
    c = collections.Counter()
    for case in t.find_all(exp.Case):
        for w in case.args.get('ifs') or []:
            th = w.args['true']
            if 'LG#' not in th.sql(dialect='snowflake') or th.find(exp.Case):
                continue
            cond = w.this
            const = cond.find(exp.Column) is None
            c['const' if const else 'data'] += 1
            if const:
                shapes[cond.sql(dialect='snowflake')[:110]] += 1
    if c:
        per[os.path.basename(f)[11:-4]] = c
        tot.update(c)
print('total', dict(tot), 'statements with guards', len(per))
for k, v in sorted(per.items(), key=lambda x: -x[1]['const'])[:28]:
    print(f"  {k:32} const {v['const']:4}  data {v['data']:4}")
print('constant guard shapes:')
for k, v in shapes.most_common(14):
    print(f"  {v:5} x  {k}")
