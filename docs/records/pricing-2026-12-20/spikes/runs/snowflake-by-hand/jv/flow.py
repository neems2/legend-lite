"""One statement as a chain (->>): flow.py IN.sql OUT.sql all|K... -> the named WITH parts become statements of the chain, read as $n; the others stay WITH parts of the statements that read them"""
import sys, re
src, out, ks = sys.argv[1], sys.argv[2], sys.argv[3:]
def split(t):
    """the parts of a leading WITH, and what follows it"""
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
        parts.append((name, t[j + 5:k - 1]))
        if t[k] == ',': i = k + 1; continue
        return parts, t[k:]
def chain(t, ks):
    parts, rest = split(t); names = [n for n, _ in parts]; body = dict(parts)
    num = lambda n: re.sub(r'\D', '', n)
    staged = [n for n in names if ks == ['all'] or num(n) in ks]
    reads = lambda b: [n for n in names if re.search(re.escape(n) + r'(?![\w"])', b)]
    done = []
    def statement(b):
        """b with its unstaged parts as its own WITH, and the staged ones as $n"""
        need = []
        def visit(x):
            for n in reads(x):
                if n in done or n in need: continue
                visit(body[n]); need.append(n) if n not in need else None
        visit(b)
        s = ('WITH ' + ', '.join('%s AS (%s)' % (n, body[n]) for n in need) + '\n' if need else '') + b.strip()
        for n in done: s = re.sub(re.escape(n) + r'(?![\w"])', '$%d' % (len(done) - done.index(n)), s)
        return s
    st = []
    for n in staged:
        st.append(statement(body[n])); done.append(n)
    st.append(statement(rest)); return st
if __name__ == '__main__':
    st = chain(open(src).read(), ks); open(out, 'w').write('\n->> '.join(st)); print(len(st), 'statements', len('\n->> '.join(st)), 'characters')
