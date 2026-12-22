"""Each statement's answer on Snowflake against DuckDB's over the same tables: against_duck.py SETUP.sql SNOW_DIR DUCK_DIR name..."""
import sys, os, re, uuid, time, math, datetime, decimal
import duckdb
setup, sd, dd, names = sys.argv[1], sys.argv[2], sys.argv[3], sys.argv[4:]
sys.argv = ['x', '1', '60', '1', setup, 'none', '--']
here = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
exec(open(os.path.join(here, 'bench.py')).read().rsplit('main()', 1)[0])
text = open(setup).read()
stm = [s.strip().rstrip(';') for s in text.split(';\n') if s.strip().rstrip(';').strip()]
def duck(s):
    s = re.sub(r'\(SELECT ROW_NUMBER\(\) OVER \(ORDER BY SEQ4\(\)\) - 1 AS g FROM TABLE\(GENERATOR\(ROWCOUNT => (\d+)\)\)\)', r'(SELECT range AS g FROM range(\1))', s)
    s = re.sub(r'SELECT ROW_NUMBER\(\) OVER \(ORDER BY SEQ4\(\)\) - 1 FROM TABLE\(GENERATOR\(ROWCOUNT => (\d+)\)\)', r'SELECT range FROM range(\1)', s)
    s = re.sub(r'DATEADD\(day, MOD\(g, 97\), ("\w+")\)', r'\1 + CAST(MOD(g, 97) AS INTEGER)', s)
    return s
d = duckdb.connect(); d.execute("SET disabled_optimizers = 'projection_pullup'")
for s in stm:
    try: d.execute(duck(s))
    except Exception as x: print("not on DuckDB:", s[:90].replace("\n", " "))
def key(r): return tuple('' if v is None else ('%.6g' % v if isinstance(v, (float, decimal.Decimal)) else str(v)) for v in r)
def num(v): return isinstance(v, (int, float, decimal.Decimal)) and not isinstance(v, bool)
dr, dt = {}, {}
for n in names:
    q = open(os.path.join(dd, n + '.sql')).read(); d.execute(q).fetchall(); t = time.time(); dr[n] = d.execute(q).fetchall(); dt[n] = time.time() - t
con = connect(); cur = con.cursor(); schema = 'LITE_PROBE_' + uuid.uuid4().hex[:12].upper(); cur.execute('CREATE SCHEMA "%s"' % schema)
try:
    cur.execute('USE SCHEMA "%s"' % schema)
    for s in stm: cur.execute(s)
    for n in names:
        cur.execute(open(os.path.join(sd, n + '.sql')).read()); q = cur.sfqid; rows = cur.fetchall()
        cur.execute('SELECT COMPILATION_TIME, EXECUTION_TIME FROM TABLE(INFORMATION_SCHEMA.QUERY_HISTORY_BY_SESSION(RESULT_LIMIT => 50)) WHERE QUERY_ID = %s', (q,)); c, e = cur.fetchone()
        # rows matched on their columns that are not measured numbers, then in order
        ids = [i for i in range(len(rows[0]))] if rows else []
        fl = [i for i in ids if any(isinstance(r[i], float) for r in rows) or any(isinstance(r[i], float) for r in dr[n])]
        k = lambda r: (tuple(str(r[i]) for i in ids if i not in fl), tuple(float(r[i] or 0) for i in fl))
        a, b = sorted(rows, key=k), sorted(dr[n], key=k); worst = 0.0; bad = 0; scale = {i: max([abs(float(r[i] or 0)) for r in b] or [1]) or 1 for i in fl}
        for x, y in zip(a, b):
            for i in ids:
                if i in fl:
                    if (x[i] is None) != (y[i] is None): bad += 1; continue
                    if x[i] is not None: worst = max(worst, abs(float(x[i]) - float(y[i])) / max(abs(float(y[i])), 1e-12 * scale[i]) if abs(float(y[i])) > 1e-9 * scale[i] else abs(float(x[i]) - float(y[i])) / scale[i])
                elif str(x[i]) != str(y[i]): bad += 1
        print('%-20s rows %d / %d  other cells that differ %d  largest relative difference %.2g   Snowflake compile %.1f s run %.1f s, DuckDB all %.2f s' % (n, len(rows), len(dr[n]), bad, worst, c / 1000, e / 1000, dt[n]))
finally:
    cur.execute('DROP SCHEMA IF EXISTS "%s"' % schema); con.close()
