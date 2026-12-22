import sys, sqlglot, collections
from sqlglot import exp
sys.setrecursionlimit(1000000)
f, alias = sys.argv[1], sys.argv[2]
t = sqlglot.parse_one(open(f).read(), read='snowflake')
for sub in t.find_all(exp.Subquery):
    if sub.alias == alias:
        r = sub.find_ancestor(exp.Select)
        reads = collections.Counter()
        for c in r.find_all(exp.Column):
            if c.find_ancestor(exp.Select) is r and c.table == alias: reads[c.name] += 1
        print('reader projects', len(r.expressions), 'join', bool(r.args.get('joins')), 'order', r.args.get('order'), 'kind', type(sub.this).__name__, 'inner order', sub.this.args.get('order'))
        if isinstance(sub.this, exp.Select):
            for p in sub.this.expressions:
                print('   ', p.alias_or_name, 'reads', reads.get(p.alias_or_name, 0), 'nodes', sum(1 for _ in p.walk()), p.sql(dialect='snowflake')[:110])
        else:
            print('    union of', len(list(sub.this.find_all(exp.Select))), reads)
        print('    reader:', r.sql(dialect='snowflake')[:700])
