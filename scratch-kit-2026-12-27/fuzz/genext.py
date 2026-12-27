"""genext.py <seed> <count> <out>: random small models whose sets extend others, in chains and across an include, with repeated lines, routes, locals and embedded lines."""
import random, sys


def lines(r, table, targets, top):
    out = []
    for p, c in [('a', 'S'), ('b', 'S2'), ('n', 'N'), ('e', 'S')]:
        for _ in range(r.choice([0, 1, 1, 1, 1, 2]) if top else r.choice([0, 0, 0, 1, 1, 2])):
            out.append('%s: %s' % (p, r.choice(['%s.%s' % (table, c), '%s.%s' % (table, c), "concat(%s.S, '%d')" % (table, r.randrange(9))]) if p != 'n' else '%s.N' % table))
    for p in ['r', 's']:
        for _ in range(r.choice([0, 1, 1, 2, 3]) if top else r.choice([0, 0, 0, 1, 1, 2, 3])):
            t = r.choice([None, None] + targets + targets)
            j = r.choice(['J1', 'J2'])
            out.append('%s%s: @%s' % (p, '' if t is None else '[%s]' % t, j) if r.random() < .93 else '%s ( x: %s.S )' % (p, table))
    for _ in range(r.choice([0, 0, 0, 0, 1])):
        out.append('+%s: String[1]: %s.S2' % (r.choice(['loc', 'loc', 'loc2', 'a']), table))
    if r.random() < .5:
        r.shuffle(out)
    return out


def text(r):
    n = r.randrange(1, 4)
    targets = ['d%d' % i for i in range(n)]
    ds = ''.join('  %sr::D%s: Relational { ~primaryKey([U.ID]) ~mainTable [r::DB] U x: U.S%s }\n' % ('*' if i == 0 else '', '[d%d]' % i, r.choice(['', '2'])) for i in range(n))
    k = r.randrange(2, 6)
    cut = r.choice([0, 0, 1, 2])            # so many sets stand in the included mapping
    sets = []
    for i in range(k):
        up = r.randrange(i) if i and r.random() < .85 else None
        cls = 'r::C' if up is None or r.random() < .7 else 'r::C1'
        body = lines(r, 'T', targets, up is None)
        table = '' if up is not None and r.random() < .7 else '~primaryKey([T.ID]) ~mainTable [r::DB] T '
        flt = r.choice(['', '', '~filter [r::DB] F ', '~distinct ']) if up is None or r.random() < .2 else ''
        sets.append((cls, i, up, '%s { %s%s\n    %s }' % ('Relational', flt, table, ',\n    '.join(body)) if not flt.startswith('~filter') or table == '' else 'Relational { %s\n    %s }' % (table.replace('~mainTable', flt.strip() + ' ~mainTable') if False else flt + table, ',\n    '.join(body))))
    def show(part, star):
        out = ''
        for cls, i, up, body in part:
            root = '*' if (cls not in star and r.random() < .8) else ''
            if root:
                star.add(cls)
            out += '  %s%s[c%d]%s: %s\n' % (root, cls, i, '' if up is None else ' extends [c%d]' % up, body)
        return out
    star = set()
    inc = show(sets[:cut], star) if cut else ''
    here = show(sets[cut:], star)
    q = ['#Q |%s.all()->project(~[p0: x|$x.a, p1: x|$x.b])->from(r::M, r::RT)' % c for c in ['r::C', 'r::C1']] + ['#Q |%s.all()->project(~[q0: x|$x.%s.x])->from(r::M, r::RT)' % (c, p) for c in ['r::C', 'r::C1'] for p in ['r', 's']]
    return '\n'.join(q) + '''
###Pure
Class r::D { x: String[0..1]; }
Class r::C { a: String[0..1]; b: String[0..1]; n: Integer[0..1]; e: String[0..1]; r: r::D[*]; s: r::D[0..1]; }
Class r::C1 extends r::C { more: String[0..1]; }
###Relational
Database r::DB
(
  Table T (ID INTEGER PRIMARY KEY, S VARCHAR(20), S2 VARCHAR(20), N INTEGER, K INTEGER)
  Table U (ID INTEGER PRIMARY KEY, S VARCHAR(20), S2 VARCHAR(20), K INTEGER)
  Join J1(T.K = U.ID)
  Join J2(T.ID = U.K)
  Filter F(T.N > 1)
)
###Mapping
''' + ('Mapping r::I\n(\n%s%s)\n' % (ds, inc) if cut else '') + 'Mapping r::M\n(\n%s%s%s)\n' % ('  include r::I\n' if cut else '', '' if cut else ds, here) + '''###Connection
RelationalDatabaseConnection r::CN { store: r::DB; type: DuckDB; specification: DuckDB { path: ':memory:'; }; auth: Test; }
###Runtime
Runtime r::RT { mappings: [ r::M ]; connections: [ r::DB: [ c: r::CN ] ]; }
'''


if __name__ == '__main__':
    seed, count, out = int(sys.argv[1]), int(sys.argv[2]), sys.argv[3]
    with open(out, 'w') as f:
        for i in range(count):
            f.write('=== x%d_%d\n%s' % (seed, i, text(random.Random(seed * 7919 + i))))
