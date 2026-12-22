"""joins.py DIR...: every join of the statements, with what each side is: a wall, a level over one, or neither; and its key"""
import sys, os, collections
src = open(os.path.join(os.path.dirname(os.path.abspath(sys.argv[0])), 'census.py')).read().rsplit('for d in sys.argv[1:]', 1)[0]
exec(src)
def holds(doc, node, depth=0):
    m = doc.__dict__.setdefault('held', {})
    k = node.name.upper() if isinstance(node, exp.Table) else id(node)
    if k not in m:
        m[k] = False
        m[k] = holds1(doc, node, depth)
    return m[k]
def holds1(doc, node, depth=0):
    walled, b = doc.body(node)
    if walled: return True
    if b is None: return False
    return any(holds(doc, s[1], depth + 1) for s0 in doc.branches(b) for s in sources(s0))
for d in sys.argv[1:]:
    c = collections.Counter(); ex = {}
    for f in sorted(os.listdir(d)):
        if not f.endswith('.sql') or f == 'setup.sql': continue
        doc = Doc(open(os.path.join(d, f)).read().strip().rstrip(';'))
        for sel in doc.root.find_all(exp.Select):
            srcs = sources(sel)
            for i, (a, n, k, on) in enumerate(srcs):
                if i == 0: continue
                left = any(holds(doc, s[1]) for s in srcs[:i]); right = holds(doc, n)
                key = (k, 'wall below left' if left else '', 'wall below right' if right else '')
                c[key] += 1; ex.setdefault(key, []).append(f)
    print('==', d)
    for k, v in c.most_common(): print('  ', v, k, sorted(set(ex[k]))[:12], len(set(ex[k])))
