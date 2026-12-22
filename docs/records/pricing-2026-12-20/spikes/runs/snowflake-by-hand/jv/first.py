"""Every DIRECTED join scans its right side first: first.py IN_DIR OUT_DIR"""
import sys, os, re, glob
src, out = sys.argv[1], sys.argv[2]; os.makedirs(out, exist_ok=True)
for f in sorted(glob.glob(src + '/*.sql')):
    t = open(f).read(); i = 0; n = 0
    while True:
        i = t.find('INNER DIRECTED JOIN ', i)
        if i < 0: break
        k = i + len('INNER DIRECTED JOIN ')
        if t[k] == '(':
            d = 0
            while True:
                d += (t[k] == '(') - (t[k] == ')'); k += 1
                if d == 0: break
        m = re.compile(r'[^\n]*? AS ("t\d+") ON ').match(t, k)
        assert m, t[k:k+80]
        e = m.end(); d = 0
        while e < len(t) and not (d == 0 and t[e] in '\n)'):
            d += (t[e] == '(') - (t[e] == ')'); e += 1
        t = t[:e] + ' FIRST(' + m.group(1) + ')' + t[e:]; n += 1
        i += 10
    open(out + '/' + os.path.basename(f), 'w').write(t)
    if n: print(os.path.basename(f), n, end='; ')
print()
