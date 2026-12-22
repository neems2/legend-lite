"""Every inner join of a statement DIRECTED, its right side scanned first where it is a level or a table, except the joins of a kept level (UNPIVOT) and joins to a lateral.
usage: directall.py IN_DIR OUT_DIR [names...]"""
import sys, os, re, glob
src, out, names = sys.argv[1], sys.argv[2], sys.argv[3:]; os.makedirs(out, exist_ok=True)
for f in sorted(glob.glob(src + '/*.sql')):
    name = os.path.basename(f)[:-4]
    if name == 'setup' or (names and name not in names): continue
    t = open(f).read(); n = 0; i = 0
    rx = re.compile(r'(?<![A-Z] )(?<!OUTER )(?:INNER )?JOIN (?=[("])')
    while True:
        m = rx.search(t, i)
        if not m: break
        before = t[max(0, m.start() - 12):m.start()]
        if re.search(r'(OUTER|LEFT|RIGHT|FULL|CROSS|ASOF|DIRECTED) $', before): i = m.end(); continue
        k = m.end()
        if t[k] == '(':
            d = 0
            while True:
                d += (t[k] == '(') - (t[k] == ')'); k += 1
                if d == 0: break
        a = re.compile(r'[^\n]*? AS ("t\d+") ON ').match(t, k)
        if not a: i = m.end(); continue
        e = a.end(); d = 0
        while e < len(t) and not (d == 0 and t[e] in '\n)'):
            d += (t[e] == '(') - (t[e] == ')'); e += 1
        t = t[:m.start()] + 'INNER DIRECTED JOIN ' + t[m.end():e] + ' FIRST(' + a.group(1) + ')' + t[e:]; n += 1
        i = m.start() + 20
    open(out + '/' + name + '.sql', 'w').write(t)
    print(name, n, end='; ')
print()
