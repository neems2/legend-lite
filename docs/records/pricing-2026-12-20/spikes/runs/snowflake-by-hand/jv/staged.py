"""Which WITH parts to store: staged.py IN.sql OUT_DIR NAME -> three rules as statement lists (temporary tables).
inputs: what a recursion reads; loops: those and the recursions; owned: those, and any part two or more of the resulting statements would write out"""
import sys, re, os
IN, OUT, NAME = sys.argv[1:4]
src = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'flow.py')).read().split("if __name__")[0].replace("src, out, ks = sys.argv[1], sys.argv[2], sys.argv[3:]", ""); exec(src)
t = open(IN).read(); parts, rest = split(t); names = [n for n, _ in parts]; body = dict(parts)
reads = lambda b: [n for n in names if re.search(re.escape(n) + r'(?![\w"])', b)]
R = {n: [m for m in reads(body[n]) if m != n] for n in names}; loops = [n for n in names if 'WITH RECURSIVE' in body[n]]
inputs = {m for n in loops for m in R[n]}
def owned(base):
    own = {n: set() for n in names}; keep = set(base)
    for m in reads(rest): own[m].add('end')
    for n in reversed(names):
        if len(own[n]) >= 2: keep.add(n)
        for m in R[n]: own[m] |= {n} if n in keep else own[n]
    return keep
num = lambda n: re.sub(r'\D', '', n)
print(NAME, 'parts', len(names), 'recursions', [num(n) for n in loops], 'what they read', sorted(int(num(n)) for n in inputs))
for tag, keep in (('inputs', inputs), ('loops', inputs | set(loops)), ('owned', owned(inputs)), ('owned_loops', owned(inputs | set(loops)))):
    st = chain(t, [num(n) for n in names if n in keep]); n = len(st)
    ref = lambda s, f: re.sub(r'\$(\d+)(?!\w)', lambda m: f(int(m.group(1))), s)
    tt = [ref(s, lambda k, i=i: '"S%d"' % (i + 1 - k)) for i, s in enumerate(st)]
    open(os.path.join(OUT, '%s_%s.sql' % (NAME, tag)), 'w').write('\n--;;\n'.join(['CREATE OR REPLACE TEMPORARY TABLE "S%d" AS %s' % (i + 1, s) for i, s in enumerate(tt[:-1])] + [tt[-1]]))
    print('  %-12s %2d statements %7d characters: %s' % (tag, n, sum(map(len, tt)), sorted(int(num(x)) for x in keep)))
