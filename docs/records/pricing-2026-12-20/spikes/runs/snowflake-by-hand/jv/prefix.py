"""Write a statement's WITH parts one at a time: prefix.py IN.sql OUT_DIR -> k01_<name>.sql .. each reading that part alone (every part before it kept), and the statement itself as z_all.sql"""
import sys, os
src, out = sys.argv[1], sys.argv[2]; os.makedirs(out, exist_ok=True)
t = open(src).read(); assert t.lstrip().upper().startswith('WITH ')
i = t.index('WITH ') + 5; parts = []
while True:
    j = t.index(' AS (', i); name = t[i:j].strip(); k = j + 4; d = 0; q = None
    while True:
        c = t[k]
        if q:
            if c == q: q = None
        elif c in '\'"': q = c
        else: d += (c == '(') - (c == ')')
        k += 1
        if d == 0 and not q: break
    parts.append((name, t[i:k]))
    if t[k] == ',': i = k + 1; continue
    break
for n, (name, _) in enumerate(parts, 1):
    open('%s/k%02d.sql' % (out, n), 'w').write('WITH ' + ', '.join(p[1] for p in parts[:n]) + '\nSELECT * FROM ' + name.split('(')[0].strip())
    print('k%02d' % n, name, len(parts[n - 1][1]), end='; ')
open(out + '/z_all.sql', 'w').write(t); print('z_all', len(t))
