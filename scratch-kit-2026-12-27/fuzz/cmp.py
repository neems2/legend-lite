import sys, collections
def rd(p):
    d, k = collections.OrderedDict(), None
    for l in open(p, encoding='utf-8', errors='replace'):
        l = l.rstrip('\n')
        if l.startswith('== '): k = l[3:]; d[k] = []
        elif k: d[k].append(l)
    return d
a, b = rd(sys.argv[1]), rd(sys.argv[2])
show = int(sys.argv[3]) if len(sys.argv) > 3 else 6
bad = [k for k in a if a[k] != b.get(k)]
ok = sum(1 for k in a if '  strict: ok' in a[k])
q = sum(1 for k in a for l in a[k] if l.startswith('  Q ')); sql = sum(1 for k in a for l in a[k] if l.startswith('  Q ') and '\tSql[' in l)
fn = sum(1 for k in a for l in a[k] if '#0\t' in l or '#1\t' in l)
print('%d models, %d compile strictly, %d functions, %d queries (%d with SQL); %d models answered differently' % (len(a), ok, fn, q, sql, len(bad)))
kinds = collections.Counter()
for k in bad:
    x, y = a[k], b.get(k, [])
    dx = [l for l in x if l not in y]; dy = [l for l in y if l not in x]
    key = (dx or dy or ['order'])[0].split(':')[0][:40]
    kinds[key] += 1
    if show > 0:
        show -= 1
        print('--', k)
        for l in dx[:4]: print('   -', l[:330])
        for l in dy[:4]: print('   +', l[:330])
print(dict(kinds.most_common(12)))
