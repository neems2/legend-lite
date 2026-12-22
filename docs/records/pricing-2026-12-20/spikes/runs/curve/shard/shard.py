"""One shard of the curve bootstrap on its own DuckDB: the quote sets sid in [lo, hi) (sid 0, the base, in the
first shard), on T threads; prints the shard's wall time and a checksum of its knots.
usage: shard.py <sql> <data dir> <lo> <hi> <threads> [staged]"""
import sys, time, re, duckdb
sql_file, data, lo, hi, T = sys.argv[1], sys.argv[2], int(sys.argv[3]), int(sys.argv[4]), int(sys.argv[5])
staged = len(sys.argv) > 6 and sys.argv[6] == "staged"
src = open(sql_file).read()
c = duckdb.connect()
c.execute("SET disabled_optimizers = 'projection_pullup'")
c.execute("SET threads = %d" % T)
import os as _os
exec(open(_os.path.join(_os.path.dirname(_os.path.abspath(__file__)), "..", "prof", "setup_tables.py")).read())   # c: the tables, quotes_base (sid 0)
c.execute("DELETE FROM quotes")
if lo == 0:
    c.execute("INSERT INTO quotes SELECT * FROM quotes_base")
a, b = max(lo, 1), hi
if b > a:
    c.execute("""INSERT INTO quotes SELECT CAST(g AS INT), "qcurve", "qk", "q" + CAST(((g) % 11) - 5 AS DOUBLE) * CAST(0.0001220703125 AS DOUBLE)
      + CAST(((g * 7 + "qk" * 3 + CASE WHEN "qcurve" = 'EUR_D' THEN 0 ELSE 1 END) % 13) - 6 AS DOUBLE) * CAST(0.000030517578125 AS DOUBLE)
      FROM quotes_base, range(A_, B_) gen(g)""".replace("A_", str(a)).replace("B_", str(b)))
def ctes(src):
    i = 5; out = []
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
        out.append((m.group(1), src[m.end():j]))
        i = j + 1
        while src[i] in ', \n': i += 1
    return out, src[i:]
import os
go = os.environ.get("SHARD_GO")
if go:   # a barrier: say ready, wait for the parent's go
    open(go + ".ready.%d" % lo, "w").close()
    while not os.path.exists(go):
        time.sleep(0.01)
t0 = time.perf_counter()
if staged:
    parts, final = ctes(src)
    for name, body in parts:
        c.execute("CREATE TEMP TABLE %s AS %s" % (name, body))
    rows = c.execute(final).fetchall()
else:
    rows = c.execute(src).fetchall()
wall = time.perf_counter() - t0
print("shard [%d, %d) on %d threads%s: %.2f s, %d rows, checksum %.12f" % (lo, hi, T, " staged" if staged else "",
      wall, len(rows), sum(r[-1] for r in rows if isinstance(r[-1], float))))
