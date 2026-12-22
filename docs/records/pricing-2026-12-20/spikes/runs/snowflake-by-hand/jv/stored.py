"""A statement with its first K WITH parts stored as tables: stored.py IN.sql SETUP_IN SETUP_OUT OUT_DIR K... -> s_K.sql each; the setup makes a table of every part up to the largest K, under its own name with an S before it"""
import sys, os
src, sin, sout, out = sys.argv[1:5]; ks = [int(k) for k in sys.argv[5:]]; os.makedirs(out, exist_ok=True)
t = open(src).read(); i = t.index('WITH ') + 5; parts = []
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
    parts.append((name, t[j + 4:k]))
    if t[k] == ',': i = k + 1; continue
    rest = t[k:]; break
def sub(b, n):
    for name, _ in parts[:n]: b = b.replace(name + ' ', '"S' + name[1:] + ' ')
    return b
setup = open(sin).read().rstrip()
if not setup.endswith(';'): setup += ';'
setup += '\n'
for n, (name, b) in enumerate(parts[:max(ks)]): setup += 'CREATE TABLE "S%s AS %s;\n' % (name[1:], sub(b, n)[1:-1])
open(sout, 'w').write(setup)
for k in ks:
    left = parts[k:]
    w = 'WITH ' + ', '.join('%s AS %s' % (n, sub(b, k)) for n, b in left) if left else ''
    open('%s/s_%d.sql' % (out, k), 'w').write(w + sub(rest, k))
print(len(parts), 'parts')
