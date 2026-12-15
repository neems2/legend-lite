"""capdiff.py <tagA> <tagB>: the captured statements that differ, ignoring the library's line numbers in a check's text."""
import re, glob, os, sys
a, b = sys.argv[1:3]
def norm(s): return re.sub(r"'\d+:\d+'", "'L:C'", s)
same = 0; real = []
for pre in ('sqlrun-', 'sql2-'):
    for f in sorted(glob.glob(f'{pre}{a}/*.sql')):
        g = f.replace(pre + a, pre + b)
        x = norm(open(f).read()); y = norm(open(g).read())
        if x == y: same += 1
        else: real.append((os.path.basename(f), len(x), len(y)))
print('same', same, '| differ', len(real))
for r in real: print('  %-46s %6d -> %6d  (%+d%%)' % (r[0], r[1], r[2], round(100 * (r[2] - r[1]) / r[1])))
