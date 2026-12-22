"""The bootstrap SQL with each top-level CTE made a table first (CREATE TABLE AS, in order), as a materialised let
would be: does DuckDB order the joins well once it has the tables' real statistics? usage: staged.py <sql> <S> <data>"""
import sys, time, json, collections, re
sys.argv, (sql_file, S, data) = sys.argv[:1], sys.argv[1:4]
src = open(sql_file).read()
assert src.startswith("WITH ")
# split the top-level CTE list: name AS ( body ), ... then the final statement
i = 5; ctes = []
while True:
    m = re.compile(r'(__let\d+) AS \(').match(src, i)
    if not m:
        break
    depth = 0; j = m.end() - 1; q = None
    while True:
        ch = src[j]
        if q:
            if ch == q: q = None
        elif ch in "'\"": q = ch
        elif ch == '(': depth += 1
        elif ch == ')':
            depth -= 1
            if depth == 0: break
        j += 1
    ctes.append((m.group(1), src[m.end():j]))
    i = j + 1
    while src[i] in ', \n': i += 1
final = src[i:]
print("%d CTEs, final statement %d chars" % (len(ctes), len(final)))
exec(open("setup.py").read())   # makes c: the connection with the tables and the scenarios (S)
t0 = time.perf_counter(); tim = []
for name, body in ctes:
    a = time.perf_counter()
    c.execute("CREATE TEMP TABLE %s AS %s" % (name, body))
    tim.append((name, time.perf_counter() - a, c.execute("SELECT COUNT(*) FROM %s" % name).fetchone()[0]))
a = time.perf_counter(); n = len(c.execute(final).fetchall()); fin = time.perf_counter() - a
print("staged: %.2f s in all (%d rows); final select %.2f s" % (time.perf_counter() - t0, n, fin))
for name, s, rows in tim:
    if s > 0.05:
        print("  %-8s %6.2f s  %9d rows" % (name, s, rows))
staged_rows = sorted(c.execute(final).fetchall(), key=lambda r: tuple(str(x) for x in r))
for name, _ in ctes:
    c.execute("DROP TABLE %s" % name)
one_rows = sorted(c.execute(src).fetchall(), key=lambda r: tuple(str(x) for x in r))
assert len(one_rows) == len(staged_rows)
worst = max(abs(a[-1] - b[-1]) for a, b in zip(one_rows, staged_rows))
same = all(a[:-1] == b[:-1] for a, b in zip(one_rows, staged_rows))
print("staged against one query: %d rows, keys the same %s, worst |z difference| %.1e" % (len(one_rows), same, worst))
