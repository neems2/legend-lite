"""expanded_top.py <file.sql> [n]: which definitions make a statement's expanded size -- each column definition's own
nodes times the number of times the expansion writes it."""
import sys, collections
sys.path.insert(0, __import__('os').path.dirname(__import__('os').path.abspath(__file__)))
import sqlglot
from sqlglot import exp
from expanded import sources
sys.setrecursionlimit(100000)

def children(node):
    for v in node.args.values():
        if isinstance(v, exp.Expression):
            yield v
        elif isinstance(v, list):
            for x in v:
                if isinstance(x, exp.Expression):
                    yield x

def main(path, top=8):
    t = sqlglot.parse_one(open(path).read(), read='snowflake')
    mult = collections.Counter()      # (id(select), name) -> times written
    own = {}                          # -> own nodes
    label = {}
    defs = {}
    def definition(sel, c):
        src = sources(sel).get(c.table) if c.table else None
        if not isinstance(src, exp.Subquery) or not isinstance(src.this, exp.Select):
            return None
        for p in src.this.expressions:
            if p.alias_or_name == c.name:
                return (src.this, p.this if isinstance(p, exp.Alias) else p, src.alias_or_name + '.' + c.name)
        return None
    # reads of each expression, in its select: own nodes and the definitions it reads
    def reads(node, sel, acc):
        if isinstance(node, exp.Column):
            d = definition(sel, node)
            if d is None:
                acc['own'] += 1
            else:
                acc['reads'][(id(d[0]), d[2])] += 1
                defs[(id(d[0]), d[2])] = d
            return
        if isinstance(node, (exp.Select, exp.Union, exp.Subquery)):
            acc['own'] += 1
            return
        acc['own'] += 1
        for ch in children(node):
            reads(ch, sel, acc)
    info = {}
    def analyse(key):
        if key in info:
            return info[key]
        sel, e, name = defs[key]
        acc = {'own': 0, 'reads': collections.Counter()}
        reads(e, sel, acc)
        info[key] = acc
        for k in acc['reads']:
            analyse(k)
        return acc
    roots = {'own': 0, 'reads': collections.Counter()}
    for p in t.expressions:
        reads(p.this if isinstance(p, exp.Alias) else p, t, roots)
    for k in ('where', 'qualify'):
        c = t.args.get(k)
        if c is not None:
            reads(c.this, t, roots)
    for k in list(roots['reads']):
        analyse(k)
    # multiplicities, top down in dependency order
    order = []
    seen = set()
    def visit(k):
        if k in seen:
            return
        seen.add(k)
        for r in info[k]['reads']:
            visit(r)
        order.append(k)
    for k in roots['reads']:
        visit(k)
    for k, n in roots['reads'].items():
        mult[k] += n
    for k in reversed(order):
        for r, n in info[k]['reads'].items():
            mult[r] += mult[k] * n
    total = roots['own'] + sum(mult[k] * info[k]['own'] for k in info)
    print(f"{path.split('/')[-1]}: expanded {total:,} (the top's own {roots['own']})")
    for k in sorted(info, key=lambda k: -mult[k] * info[k]['own'])[:top]:
        e = defs[k][1].sql(dialect='snowflake')
        print(f"  {mult[k] * info[k]['own']:>9,} = {mult[k]:>6,} x {info[k]['own']:>4} nodes  {defs[k][2]:24s} {e[:110]}")

if __name__ == '__main__':
    main(sys.argv[1], int(sys.argv[2]) if len(sys.argv) > 2 else 8)
