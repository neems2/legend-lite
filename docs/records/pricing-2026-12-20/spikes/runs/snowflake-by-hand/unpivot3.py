"""As unpivot2.py, but one UNPIVOT a level: of a constant column added to it, every other column passing beside it.
usage: unpivot3.py N out_dir in.sql...      CTES=1 also puts one after each CTE read more than once"""
import sys, os, sqlglot
from sqlglot import exp
sys.argv_saved = sys.argv
import importlib.util
here = os.path.dirname(os.path.abspath(__file__))
spec = importlib.util.spec_from_file_location('u2', os.path.join(here, 'unpivot2.py')); u2 = importlib.util.module_from_spec(spec); spec.loader.exec_module(u2)
class One(u2.Fencer):
    def wrap(self, sql, names):
        self.count += 1; k = self.count
        return 'SELECT %s FROM (SELECT %s, 1 AS "__d%d" FROM (%s) AS "__s") UNPIVOT ("__o%d" FOR "__c%d" IN ("__d%d"))' % (
            ', '.join('"%s"' % n for n in names), ', '.join('"__s"."%s" AS "%s"' % (n, n) for n in names), k, sql, k, k, k)
    def fence(self, node, names, pick, alias=None):
        inner = node.this if isinstance(node, exp.Subquery) else node
        node.set('this', sqlglot.parse_one(self.wrap(inner.sql(dialect='snowflake'), names), read='snowflake'))
if __name__ == '__main__':
    os.makedirs(u2.OUT, exist_ok=True)
    for f in sys.argv[3:]:
        t = sqlglot.parse_one(open(f).read(), read='snowflake'); z = One(t); z.visit(t, {})
        if os.environ.get('CTES'):
            w = t.args.get('with_') or t.args.get('with')
            for c in (w.expressions if w else []):
                if z.refs.get(c.alias, 0) > 1 and isinstance(c.this, exp.Select) and not (c.this.args.get('with_') or c.this.args.get('with')):
                    names = [p.alias_or_name for p in c.this.expressions]
                    if '*' not in names: c.set('this', sqlglot.parse_one(z.wrap(c.this.sql(dialect='snowflake'), names), read='snowflake'))
        open(os.path.join(u2.OUT, os.path.basename(f)), 'w').write(t.sql(dialect='snowflake') if z.count else open(f).read())
        print('%-28s %3d fences' % (os.path.basename(f), z.count))
