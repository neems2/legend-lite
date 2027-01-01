# serializer.py: the serializer's options (use-cases/serializer-options) asked of legend-engine itself.
#
#   serializer.py services   eng/serializer.pure and eng/serializer.args: each question a service with one test, for
#                            bazel run //tools/engine-runner:testable -- eng/serializer.pure $(cat eng/serializer.args)
#                                --dump=eng/serializer
#   serializer.py compare    each dumped answer against the one recorded for DuckDB; legend-engine's are kept in
#                            serializer-options.engine.json, null where it gives none (a format it does not take; a
#                            class under the fetched one in the tree of a class no set makes, which it cannot be asked)
#
# A question of the file that serializes nothing (Pure's own format, which reads a pattern as a fetch's does) is not
# asked. legend-engine's grammar has no alloyConfig: a call of it is asked as the object Pure's function makes
# (graphFetch.pure).
import io, json, os, re, sys
import suite
HERE = suite.HERE
FILE = suite.U + 'serializer-options.txt'
MADE = ("^meta::pure::graphFetch::execution::AlloySerializationConfig(typeKeyName=%s, includeType=%s, includeEnumType=%s, "
        "%sremovePropertiesWithNullValues=%s, removePropertiesWithEmptySets=%s, fullyQualifiedTypePath=%s, "
        "includeObjectReference=%s)")


def made(m):
    a = [x.strip() for x in m.group(1).split(', ')]
    if len(a) == 4:
        return MADE % ("'@type'", a[0], a[1], '', a[2], a[3], 'true', 'false')
    return MADE % (a[5], a[0], a[1], 'dateTimeFormat=%s, ' % a[2], a[3], a[4], a[6], a[7])


def packed(s, pk):
    return re.sub(r'(?<![\w:])([st])::', pk + r'\1::', s)


def questions():
    models, seeds, asks = {}, {}, []
    for kind, head, body in suite.parse(FILE):
        if kind == 'seed':
            seeds[head[0]] = body
        elif kind == 'model':
            models[head[0]] = body
        elif kind == 'q' and '->serialize(' in body[0]:
            asks.append((head[0], head[1], head[2], body[0]))
    return models, seeds, asks


def services():
    models, seeds, asks = questions()
    out, args = [], []
    for m, text in models.items():
        pk = m.lower() + '_'
        body = '\n'.join(text).replace('t::DB: [ c: t::C ], ModelStore', 'ModelStore')
        out.append(packed(body, pk))
        if m in seeds:
            cols = {t: [c.split()[0] for c in cs.split(',')]
                    for t, cs in re.findall(r'Table (\w+) \(([^()]*(?:\(\d+\)[^()]*)*)\)', body)}
            rows = {}
            for r in seeds[m]:
                cells = r.split('|')
                rows.setdefault(cells[0], []).append(','.join('' if c == 'null' else c for c in cells[1:]))
            data = ';\n'.join("    default.%s:\n      '%s\\n' +\n%s" % (
                t, ','.join(cols[t]), ' +\n'.join("      '%s\\n'" % r for r in rs)) for t, rs in rows.items())
            out.append('###Data\nData %st::Seed\n{\n  Relational\n  #{\n%s;\n  }#\n}' % (pk, data))
    for m, name, rt, query in asks:
        pk = m.lower() + '_'
        svc = '%s_%s' % (m, name)
        data = 'data: [ connections: [ c: Reference #{ %st::Seed }# ] ]\n      ' % pk if m in seeds else ''
        query = re.sub(r'meta::pure::graphFetch::execution::alloyConfig\(([^()]*)\)', made, query)
        out.append('''###Service
Service demo::%s
{
  pattern: '/demo/%s';
  documentation: 'x';
  execution: Single { query: |%s; mapping: %st::M; runtime: %s; }
  testSuites: [ s_%s: { %stests: [ t: { serializationFormat: PURE; asserts: [ a: EqualToJson #{ expected: ExternalFormat #{ contentType: 'application/json'; data: '[]'; }#; }# ] } ] } ]
}''' % (svc, svc.lower(), packed(query, pk), pk, packed(rt, pk), svc, data))
        args.append('--testable=demo::' + svc)
    os.makedirs(HERE + 'eng', exist_ok=True)
    io.open(HERE + 'eng/serializer.pure', 'w', encoding='utf-8').write('\n'.join(out) + '\n')
    io.open(HERE + 'eng/serializer.args', 'w').write(' '.join(args))
    print(len(args), 'services')


def canon(rows, ordered):
    """The rows as one text that keeps each object's order of keys. The rows are sorted, as the suite records them, and
    a table's lists too, which come in no stated order."""
    def norm(x):
        if isinstance(x, list):
            ys = [norm(y) for y in x]
            return ys if ordered else sorted(ys, key=json.dumps)
        return {k: norm(y) for k, y in x.items()} if isinstance(x, dict) else x
    return json.dumps(sorted((norm(r) for r in rows), key=json.dumps), separators=(',', ':'))


def compare():
    _, seeds, asks = questions()
    rec = suite.recorded(io.open(FILE, encoding='utf-8').read())
    engine, same, differs, refused, raises = {}, 0, [], [], []
    for m, name, _, _ in asks:
        k = '%s/%s' % (m, name)
        lite = rec[k]['answer']
        dump = HERE + 'eng/serializer/s_%s_%s___t.actual.json' % (m, name)
        if not os.path.exists(dump):
            # legend-engine gives no answer: what it says is in the run's report
            engine[k] = None
            raises.append((k, lite)); continue
        t = io.open(dump, encoding='utf-8').read()
        v = json.loads(re.sub(r'"%s_s::' % m.lower(), '"s::', t))
        engine[k] = v = v if isinstance(v, list) else [v]
        if lite.startswith('!'):
            refused.append((k, lite)); continue
        rows = [json.loads(r)[0] for r in lite.split('\n')]
        if canon(rows, m not in seeds) == canon(v, m not in seeds):
            same += 1
        else:
            differs.append((k, canon(rows, True), canon(v, True)))
    json.dump(engine, io.open(HERE + 'serializer-options.engine.json', 'w', encoding='utf-8'), indent=0, sort_keys=False)
    print('%d questions: lite on DuckDB answers %d as legend-engine does, %d otherwise, and refuses %d; '
          'legend-engine answers %d not at all'
          % (len(asks), same, len(differs), len(refused), len(raises)))
    for k, lite in raises:
        print('  legend-engine raises  %s\n     lite          %s' % (k, lite.replace('\n', ' ')[:150]))
    for k, a, b in differs:
        print('  differs  %s\n     lite          %s\n     legend-engine %s' % (k, a, b))
    for k, why in refused:
        print('  refused  %s  %s\n     legend-engine %s' % (k, why[:110], canon(engine[k], True)))


if __name__ == '__main__':
    {'services': services, 'compare': compare}[sys.argv[1]]()
