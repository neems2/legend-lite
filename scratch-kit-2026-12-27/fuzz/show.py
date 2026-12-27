import sys, difflib, re
def rd(p, want):
    out, on = [], False
    for l in open(p, encoding='utf-8', errors='replace'):
        l = l.rstrip('\n')
        if l.startswith('== '): on = l[3:] == want
        elif on: out.append(l)
    return out
a, b, k = rd(sys.argv[1], sys.argv[3]), rd(sys.argv[2], sys.argv[3]), sys.argv[3]
for x, y in zip(a, b):
    if x != y:
        i = next(i for i in range(min(len(x), len(y))) if x[i] != y[i])
        s = max(0, i - 160)
        print('@', i, len(x), len(y)); print('  A', x[s:i + 260]); print('  B', y[s:i + 260])
