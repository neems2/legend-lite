"""How large each statement would be with every WITH part written out at every read, through every level: written_out.py DIR... -> characters written, characters written out, the ratio, recursions"""
import sys, os, re, glob
src = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'flow.py')).read().split("if __name__")[0].replace("src, out, ks = sys.argv[1], sys.argv[2], sys.argv[3:]", ""); exec(src)
def size(t):
    """characters written out: a WITH list anywhere at the front; a recursion's own name counts as itself"""
    s = t.strip()
    if not re.match(r'WITH\b', s, re.I): return len(s)
    s2 = re.sub(r'^WITH RECURSIVE ', 'WITH ', s)
    try: parts, rest = split(s2)
    except Exception: return len(s)
    names = [n.split('(')[0].strip() for n, _ in parts]; ex = {}
    def cost(b, own=None):
        c = size(b) if own is None and False else len(b)
        for n in names:
            if n == own or n not in ex: continue
            k = len(re.findall(re.escape(n) + r'(?![\w"])', b))
            if k: c += k * ex[n]
        return c
    for (n, b), nm in zip(parts, names): ex[nm] = cost(b, nm)
    return cost(rest)
if __name__ == '__main__':
    rows = []
    for d in sys.argv[1:]:
        for f in sorted(glob.glob(d + '/*.sql')):
            t = open(f).read(); rows.append((size(t), len(t), 'WITH RECURSIVE' in t, os.path.basename(f)[:-4], d))
    rows.sort(reverse=True)
    for r in rows[:45]: print('%12d written out  %7d as it is  %8.1fx  %s  %s (%s)' % (r[0], r[1], r[0] / r[1], 'recursion' if r[2] else '         ', r[3], r[4]))
    print(len(rows), 'statements; over 1,000,000:', sum(r[0] > 1e6 for r in rows), 'over 300,000:', sum(r[0] > 3e5 for r in rows), 'over 100,000:', sum(r[0] > 1e5 for r in rows))
