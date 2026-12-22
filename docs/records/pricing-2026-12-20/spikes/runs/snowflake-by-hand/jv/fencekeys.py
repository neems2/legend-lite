"""Keep (UNPIVOT) the level a join's computed key comes from, where Snowflake would otherwise compute it from two or more sources; a key added up in the ON itself is first made a column of its own level.
usage: fencekeys.py IN_DIR OUT_DIR [names...]"""
import sys, os, re, glob
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import sqlglot
from sqlglot import exp
import importlib.util
spec = importlib.util.spec_from_file_location('direct', os.path.join(os.path.dirname(os.path.abspath(__file__)), 'direct.py')); D = importlib.util.module_from_spec(spec); spec.loader.exec_module(D)
def opening(t, close):
    d, i = 0, close
    while True:
        if t[i] == ')': d += 1
        elif t[i] == '(':
            d -= 1
            if d == 0: return i
        i -= 1
def fence(t, al):
    m = re.search(r'\) AS "%s"' % al, t)
    if m is None: return t, False          # already kept, or a table
    o = opening(t, m.start()); head = re.compile(r'\(\s*SELECT ').match(t, o)
    if head is None: return t, False
    n = al[1:]
    if '"__d%s"' % n in t: return t, False
    t = t[:m.start() + 1] + ' UNPIVOT ("__o%s" FOR "__c%s" IN ("__d%s"))' % (n, n, n) + t[m.start() + 1:]
    return t[:head.end()] + '1 AS "__d%s", ' % n + t[head.end():], True
def step(text):
    """the first join (in the tree's order) whose key still comes from two or more sources: what to do about it"""
    tr = sqlglot.parse_one(text, read='snowflake'); a = D.A(tr)
    for s in tr.find_all(exp.Select):
        its = {i.alias_or_name: i for i in D.items(s)}
        for j in s.args.get('joins') or []:
            on = j.args.get('on')
            if on is None or (j.side or '').upper() in ('LEFT', 'RIGHT', 'FULL') or not isinstance(j.this, (exp.Subquery, exp.Table)): continue
            me = j.this.alias_or_name
            for c in D.conj(on):
                if not isinstance(c, exp.EQ): continue
                for x, y in ((c.left, c.right), (c.right, c.left)):
                    mine = {k.table for k in x.find_all(exp.Column)}; theirs = {k.table for k in y.find_all(exp.Column)}
                    if mine == {me} and theirs and me not in theirs and len(a.expr(y, s, ())) > 1:
                        yield (me, sorted(theirs), y.sql('snowflake'), list(its))
def wrap(t, me, theirs, order):
    """FROM a JOIN b ON .. JOIN me ON me.k = f(a, b): a and b become one level, kept"""
    before = order[:order.index(me)]; last = before[-1]
    j = re.search(r'\n *JOIN (?:\((?:(?!\n *JOIN ).)*?\)|"[^"]+") AS "%s" ON ' % me, t, re.S)
    m = re.search(r'\) AS "%s" ON ' % me, t); o = opening(t, m.start()); js = t.rindex('\n', 0, o)
    f = re.search(r'\) AS "%s"' % before[0], t); fo = opening(t, f.start()); fs = t.rindex('FROM', 0, fo)
    inner = t[fs:js]; new = 'w' + before[-1][1:]; n = new
    rest_on = t[m.end():]
    stars = ', '.join('"%s".*' % b for b in before)
    e = m.end(); d = 0
    while e < len(t) and not (d == 0 and t[e] in '\n)'):
        d += (t[e] == '(') - (t[e] == ')'); e += 1
    on = t[m.end():e]
    lhs, rhs = [z.strip() for z in on.split(' = ')]
    keyx, other = (rhs, lhs) if ('"%s".' % me) in lhs else (lhs, rhs)
    level = 'FROM (SELECT 1 AS "__d%s", %s, %s AS "__k%s" %s) UNPIVOT ("__o%s" FOR "__c%s" IN ("__d%s")) AS "%s"' % (n, stars, keyx, n, inner, n, n, n, new)
    head = t[:fs]; q = head.rindex('SELECT ', 0, fs)
    # the select list of this level is from its SELECT to the FROM: the last SELECT whose list ends here
    k = fs - 1; d = 0
    while True:
        if t[k] == ')': d += 1
        elif t[k] == '(':
            if d == 0: break
            d -= 1
        k -= 1
    lst = t[k:fs]
    for b in before: lst = lst.replace('"%s".' % b, '"%s".' % new)
    tail = t[js:m.end()] + other + ' = "%s"."__k%s"' % (new, n) + t[e:]
    # what follows the join in this level (another join, a filter) reads the new level too
    end = len(t[js:m.end()]) + len(other + ' = "%s"."__k%s"' % (new, n)); d = 0; z = end
    while z < len(tail):
        if tail[z] == '(': d += 1
        elif tail[z] == ')':
            if d == 0: break
            d -= 1
        z += 1
    seg = tail[end:z]
    for b in before: seg = seg.replace('"%s".' % b, '"%s".' % new)
    return t[:k] + lst + level + tail[:end] + seg + tail[z:]
if __name__ == '__main__':
    src, out, names = sys.argv[1], sys.argv[2], sys.argv[3:]; os.makedirs(out, exist_ok=True)
    for f in sorted(glob.glob(src + '/*.sql')):
        name = os.path.basename(f)[:-4]
        if name == 'setup' or (names and name not in names): continue
        t = open(f).read(); kept = []; wrapped = []
        for _ in range(60):
            todo = list(step(t))
            if not todo: break
            me, theirs, y, order = todo[-1]     # the deepest first
            if len(theirs) == 1:
                t, ok = fence(t, theirs[0])
                if not ok: print('CANNOT', name, me, theirs, y[:80]); break
                kept.append(theirs[0])
            else:
                t = wrap(t, me, theirs, order); wrapped.append(me)
        open(out + '/' + name + '.sql', 'w').write(t); print(name, 'kept', len(kept), 'wrapped', len(wrapped), 'UNPIVOT', t.count('UNPIVOT'), 'was', open(f).read().count('UNPIVOT'))
