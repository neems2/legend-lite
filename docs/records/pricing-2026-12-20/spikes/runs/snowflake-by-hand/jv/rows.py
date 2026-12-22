"""Run one Snowflake text and DuckDB's own, and print the rows side by side: rows.py SETUP.sql SNOW.sql DUCK.sql [KEYS]"""
import sys, os, re, uuid
import duckdb
setup, sf, df = sys.argv[1:4]; keys = int(sys.argv[4]) if len(sys.argv) > 4 else 3
here = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
a = open(os.path.join(here, 'jv/against_duck.py')).read()
sys.argv = ['x', '1', '100', '1', setup, 'none', '--']
exec(open(os.path.join(here, 'bench.py')).read().rsplit('main()', 1)[0])
exec(a[a.index('def duck'):a.index('d = duckdb')])
stm = [s.strip().rstrip(';') for s in open(setup).read().split(';\n') if s.strip().rstrip(';').strip()]
def duck2(s):
    s = duck(s); return re.sub(r'\(SELECT g AS "g" FROM \(SELECT range AS g FROM range\((\d+)\)\) WHERE g >= 1\)', r'(SELECT range AS "g" FROM range(1, \1))', s)
d = duckdb.connect(); d.execute("SET disabled_optimizers = 'projection_pullup'")
for s in stm:
    try: d.execute(duck2(s))
    except Exception as x: print('not on DuckDB:', s[:80].replace('\n', ' '))
dr = {tuple(map(str, r[:keys])): r for r in d.execute(open(df).read()).fetchall()}
con = connect(); cur = con.cursor(); schema = 'LITE_PROBE_' + uuid.uuid4().hex[:12].upper(); cur.execute('CREATE SCHEMA "%s"' % schema)
try:
    cur.execute('USE SCHEMA "%s"' % schema)
    for s in stm: cur.execute(s)
    cur.execute(open(sf).read()); sr = {tuple(map(str, r[:keys])): r for r in cur.fetchall()}
finally:
    cur.execute('DROP SCHEMA IF EXISTS "%s"' % schema); con.close()
worst = 0; diffs = []
for k in sorted(set(dr) | set(sr)):
    x, y = sr.get(k), dr.get(k)
    if x is None or y is None: print(k, 'snow', x, 'duck', y); continue
    for u, v in zip(x[keys:], y[keys:]):
        if isinstance(v, float) or isinstance(u, float): w1 = abs(float(u) - float(v)) / (abs(float(v)) or 1); diffs.append((w1, k, u, v)); worst = max(worst, w1)
        elif str(u) != str(v): print(k, 'snow', x, 'duck', y)
print(len(sr), 'rows on Snowflake,', len(dr), 'on DuckDB; largest relative difference %.3g' % worst)
for x in sorted(diffs, reverse=True)[:4]: print('   %.3g' % x[0], *x[1:])
