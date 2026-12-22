"""Statement lists on Snowflake (split by '--;;') against DuckDB's rows over the same tables, at full precision: listrows.py SETUP.sql DUCK.sql LIST.sql..."""
import sys, os, re, uuid, time, decimal
import duckdb
setup, duck_sql, lists = sys.argv[1], sys.argv[2], sys.argv[3:]
sys.argv = ['x', '1', '170', '1', setup, 'none', '--']
here = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
exec(open(os.path.join(here, 'bench.py')).read().rsplit('main()', 1)[0])
stm = [s.strip().rstrip(';') for s in open(setup).read().split(';\n') if s.strip().rstrip(';').strip()]
d = duckdb.connect(); d.execute("SET disabled_optimizers = 'projection_pullup'")
for s in stm:
    try: d.execute(re.sub(r'\(SELECT ROW_NUMBER\(\) OVER \(ORDER BY SEQ4\(\)\) - 1 AS g FROM TABLE\(GENERATOR\(ROWCOUNT => (\d+)\)\)\)', r'(SELECT range AS g FROM range(\1))', s))
    except Exception as x: pass
t = time.time(); ref = d.execute(open(duck_sql).read()).fetchall(); print('DuckDB %.2f s, %d rows' % (time.time() - t, len(ref)))
con = connect(); cur = con.cursor(); schema = 'LITE_PROBE_' + uuid.uuid4().hex[:12].upper(); cur.execute('CREATE SCHEMA "%s"' % schema)
def fl(v): return isinstance(v, (float, decimal.Decimal))
try:
    cur.execute('USE SCHEMA "%s"' % schema)
    for s in stm: cur.execute(s)
    for l in lists:
        t = time.time(); part = open(l).read().split('\n--;;\n'); ids = []
        for s in part: cur.execute(s); ids.append(cur.sfqid)
        rows = cur.fetchall(); w = time.time() - t; c = e = 0
        for q in ids:
            cur.execute('SELECT COMPILATION_TIME, EXECUTION_TIME FROM TABLE(INFORMATION_SCHEMA.QUERY_HISTORY_BY_SESSION(RESULT_LIMIT => 100)) WHERE QUERY_ID = %s', (q,)); x, y = cur.fetchone(); c += x; e += y
        n = len(rows[0]) if rows else 0; F = [i for i in range(n) if any(fl(r[i]) for r in rows) or any(fl(r[i]) for r in ref)]; I = [i for i in range(n) if i not in F]
        k = lambda r: tuple(str(r[i]) for i in I); a = {k(r): r for r in rows}; b = {k(r): r for r in ref}
        print('%-34s %d statements, wall %.1f s (compile %.1f, run %.1f), rows %d against %d, keys unlike %d%s' % (os.path.basename(l), len(part), w, c / 1000, e / 1000, len(rows), len(ref), len(set(a) ^ set(b)), '' if len(a) == len(rows) and len(b) == len(ref) else ' KEYS REPEAT'))
        for i in F:
            big = max(abs(float(r[i] or 0)) for r in ref) or 1; both = [(abs(float(a[q][i] or 0) - float(b[q][i] or 0)), q) for q in a if q in b]
            worst = max(both); nul = sum((a[q][i] is None) != (b[q][i] is None) for q in a if q in b)
            rel = max((abs(float(a[q][i]) - float(b[q][i])) / abs(float(b[q][i])) for q in a if q in b and b[q][i] and a[q][i] is not None and abs(float(b[q][i])) > 1e-6 * big), default=0)
            print('     column %d: largest difference %.2g (of values up to %.4g), relative %.2g, NULLs unlike %d' % (i, worst[0], big, rel, nul))
finally:
    cur.execute('DROP SCHEMA IF EXISTS "%s"' % schema); con.close()
