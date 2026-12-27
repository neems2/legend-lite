"""random-gaps.py <seed> <count> <file>: random small models with lines lite does not support, each written twice for
RandomGaps.java: once with the unsupported text and once with a supported text of the same place that leaves a mark in
whatever SQL reads it. A query whose SQL holds no mark reads nothing lite does not support, so it must answer alike on
both; a query whose SQL holds one must be refused. The models are random-models.py's, queries aside."""
import importlib.util, os, random, re, sys

spec = importlib.util.spec_from_file_location(
    'models', os.path.join(os.path.dirname(os.path.abspath(__file__)), 'random-models.py'))
models = importlib.util.module_from_spec(spec)
spec.loader.exec_module(models)

MARK, NUMBER = 'GAPMARK', '778899'


class Gapped(models.Model):
    """texts(): the model as lite cannot write all of it, the same model marked, and the queries"""

    def texts(self, g):
        whole = self.text()
        body = whole[whole.index('###Pure'):]
        store, rest = body.split('###Mapping\n')
        mapping, conn = rest.split('###Connection')
        rate = g.choice([0.03, 0.08, 0.2])
        rows_too = g.random() < 0.25         # what makes a set's rows may be unsupported too, not its lines alone
        kept = []

        def keep(m):
            kept.append(m.group(0))
            return '\x04%d\x05' % (len(kept) - 1)

        if not rows_too:
            mapping = '\n'.join(keep(re.match('.*', line)) if '~distinct' in line else line for line in mapping.split('\n'))
            mapping = re.sub(r'~filter (\[r::DB\] )?(@\S+( > @\S+)* \| \[r::DB\] )?\w+|~groupBy \( .*? \)', keep, mapping)
        joins, filters = {}, set()
        spots = 0

        def pick():
            nonlocal spots
            hit = g.random() < rate
            spots += hit
            return hit

        def column(m):
            if not pick():
                return m.group(0)
            lead, rel, col = m.groups()
            left, inside = ('', '[r::DB] ') if lead == '[r::DB] ' else (lead, '')
            marked = "concat(%s%s.S, '%s')" % (inside, rel, MARK) if col == 'S' else 'plus(%s%s.N, %s)' % (inside, rel, NUMBER)
            return '%s\x01chr(%s%s.N)\x02%s\x03' % (left, inside, rel, marked)

        def join(m):
            if not pick():
                return m.group(0)
            joins[m.group(1)] = True
            return '@O' + m.group(1)

        def rows(m):
            if not pick():
                return m.group(0)
            filters.add(m.group(1))
            return '~filter [r::DB] G' + m.group(1)

        mapping = re.sub(r'(\[r::DB\] |\| )([TV]\d)\.([SN])\b', column, mapping)
        mapping = re.sub(r'@([JLB]_\w+_\w+)', join, mapping)
        mapping = re.sub(r'~filter \[r::DB\] F(\w+)', rows, mapping)
        while '\x04' in mapping:
            mapping = re.sub('\x04(\\d+)\x05', lambda m: kept[int(m.group(1))], mapping)

        def view(m):
            return m.group(1) + column(re.match(r'(\| |)([TV]\d)\.([SN])', m.group(2))) if g.random() < 0.3 else m.group(0)
        store = store if not rows_too else re.sub(r'(  View V\d \( (?:~filter [^:]*?)?ID: \S+ PRIMARY KEY, S: (?:@\w+ \| )?)(T\d\.S)\b', view, store)
        if not spots:
            return None
        made = []
        for name in sorted(joins):
            text = re.search(r'  Join %s\((.*)\)\n' % name, store).group(1)
            left = text.split('.')[0]
            made.append("  Join O%s(%s and \x01chr(%s.N) = 'x'\x02%s.S != '%s'\x03)" % (name, text, left, left, MARK))
        for name in sorted(filters):
            rel = name if name[0] == 'V' else 'T' + name
            made.append("  Filter G%s(\x01chr(%s.N) = 'x'\x02%s.S = '%s'\x03)" % (name, rel, rel, MARK))
        store = store.replace(')\nDatabase r::DB2', ''.join(m + '\n' for m in made) + ')\nDatabase r::DB2')
        text = store + '###Mapping\n' + mapping + '###Connection' + conn
        spot = re.compile('\x01(.*?)\x02(.*?)\x03')
        return spot.sub(r'\1', text), spot.sub(r'\2', text), self.queries(g), 'rows' if rows_too else 'lines'

    def queries(self, g):
        roots = sorted({s['cls'] for own in self.sets.values() for s in own if s['root']})
        asked = []
        for c in g.sample(roots, min(3, len(roots))):
            vis = self.visible(c)
            plain = [n for n, (ty, m) in vis.items() if ty not in self.classes]
            other = g.choice(plain) if plain else None
            forms = ['|{c}.all()->project(~[v: x|$x.%s])' % n for n in plain]
            for n in plain:
                if other:
                    forms += [s.format(c='{c}', n=n, m=other) for s in (
                        '|{c}.all()->filter(x|$x.{n}->isEmpty())->project(~[v: x|$x.{m}])',
                        "|{c}.all()->groupBy([x|$x.{n}], [agg(x|$x.{m}, y|$y->count())], ['a', 'b'])")]
            for n, (ty, m) in vis.items():
                if ty not in self.classes:
                    continue
                inner = self.visible(ty)
                leaves = [i for i, (t, _) in inner.items() if t not in self.classes]
                if not leaves:
                    continue
                i = g.choice(leaves)
                forms += [s.replace('{n}', n).replace('{i}', i) for s in (
                    '|{c}.all()->project(~[v: x|$x.{n}.{i}])',
                    '|{c}.all()->project(~[v: x|$x.{n}->isEmpty()])',
                    '|{c}.all()->project(~[v: x|$x.{n}->size()])',
                    '|{c}.all()->project(~[v: x|$x.{n}->filter(f|$f.{i}->isNotEmpty()).{i}])',
                    '|{c}.all().{n}->project(~[v: f|$f.{i}])')]
                if other:
                    forms += [s.replace('{n}', n).replace('{i}', i).replace('{m}', other) for s in (
                        '|{c}.all()->filter(x|$x.{n}->isEmpty())->project(~[v: x|$x.{m}])',
                        '|{c}.all()->filter(x|$x.{n}->isNotEmpty())->project(~[v: x|$x.{m}])',
                        '|{c}.all()->filter(x|$x.{n}->exists(f|$f.{i}->isNotEmpty()))->project(~[v: x|$x.{m}])',
                        '|{c}.all()->filter(x|$x.{n}.{i}->isEmpty())->project(~[v: x|$x.{m}])',
                        '|{c}.all()->graphFetch(#{ {c} { {m}, {n} { {i} } } }#)->serialize(#{ {c} { {m}, {n} { {i} } } }#)')]
                for z, (t2, _) in inner.items():
                    if t2 in self.classes:
                        deep = [k for k, (t, _) in self.visible(t2).items() if t not in self.classes]
                        if deep:
                            forms.append('|{c}.all()->project(~[v: x|$x.%s.%s.%s])' % (n, z, g.choice(deep)))
                            if other:
                                forms.append('|{c}.all()->filter(x|$x.%s.%s->isEmpty())->project(~[v: x|$x.%s])' % (n, z, other))
            asked += [f.replace('{c}', c) for f in g.sample(forms, min(9, len(forms)))]
        return asked


if __name__ == '__main__':
    seed, count, out = int(sys.argv[1]), int(sys.argv[2]), sys.argv[3]
    with open(out, 'w') as f:
        for i in range(count):
            made = Gapped(random.Random(seed * 1000003 + i)).texts(random.Random(seed * 7919 + i))
            if made:
                f.write('=== %s%d_%d\n%s=-=\n%s%s' % (made[3], seed, i, made[0], made[1], ''.join('#Q %s\n' % q for q in made[2])))
