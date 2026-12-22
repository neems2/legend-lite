"""better_snow.py SETUP(par|big) LIMIT_S WORKERS program...: the better-written pricing programs, as lite writes them for Snowflake (snow2/), against
DuckDB's answers to lite's DuckDB SQL (pure/*.sql) over the same tables. Compile and run times from Snowflake's own history."""
import sys, os, re, uuid, time, decimal, threading, queue
import duckdb
which, limit, workers, names = sys.argv[1], sys.argv[2], int(sys.argv[3]), sys.argv[4:]
sys.argv = ['x', '1', limit, '1']
S = '/tmp/claude-0/s/192911261376/scratchpad'
exec(open(S + '/probe/sfb/bench.py').read().rsplit('main()', 1)[0])
stm = [s.strip().rstrip(';') for s in open(f'{S}/probe/sfb/jv/hand/setup_{which}.sql').read().split(';\n') if s.strip().rstrip(';').strip()]
stm = [s for s in stm if not re.search(r'\btrades\b', s)]
def strikes(lo, hi, n=100): return ['CREATE TABLE trades ("trade" INTEGER NOT NULL, "k" DOUBLE NOT NULL)', 'INSERT INTO trades VALUES ' + ', '.join('(%d, %r)' % (i, lo + (hi - lo) * i / (n - 1)) for i in range(n)),
    'CREATE TABLE one ("x" INTEGER NOT NULL)', 'INSERT INTO one VALUES (1)']
sets = {'rates': stm, 'puts': strikes(80.0, 120.0), 'swaptions': strikes(0.02, 0.04)}
place = lambda n: 'puts' if n.startswith('puts') else 'swaptions' if n.startswith('swaptions') else 'rates'
def duck(s):
    s = re.sub(r'\(SELECT ROW_NUMBER\(\) OVER \(ORDER BY SEQ4\(\)\) - 1 AS g FROM TABLE\(GENERATOR\(ROWCOUNT => (\d+)\)\)\)', r'(SELECT range AS g FROM range(\1))', s)
    s = re.sub(r'SELECT ROW_NUMBER\(\) OVER \(ORDER BY SEQ4\(\)\) - 1 FROM TABLE\(GENERATOR\(ROWCOUNT => (\d+)\)\)', r'SELECT range FROM range(\1)', s)
    return re.sub(r'DATEADD\(day, MOD\(g, 97\), ("\w+")\)', r'\1 + CAST(MOD(g, 97) AS INTEGER)', s)
def text(n, d, q):
    if not n.startswith('total_'): return open(f'{S}/better/{d}/{n}.sql').read()
    return 'SELECT COUNT(*), %s FROM (%s) AS x' % (TOTAL[n].replace('`', q), open(f'{S}/better/{d}/{n[6:]}.sql').read())
TOTAL = {'total_scenarios': 'COUNT(DISTINCT `trade`), COUNT(DISTINCT `sid`), SUM(`npv`), SUM(ABS(`npv`)), MAX(`npv`), MIN(`npv`)'}
used = sorted({place(n) for n in names}); dr, dt = {}, {}
for p in used:
    d = duckdb.connect(); d.execute("SET disabled_optimizers = 'projection_pullup'; SET threads = 4; SET memory_limit = '6GB'")
    for s in sets[p]:
        try: d.execute(duck(s))
        except Exception as x: print('not on DuckDB:', s[:80].replace('\n', ' '), str(x)[:80])
    for n in names:
        if place(n) == p: t = time.time(); dr[n] = d.execute(text(n, 'pure', '')).fetchall(); dt[n] = time.time() - t
    d.close()
def compare(rows, want):
    ids = range(len(want[0]) if want else 0); fl = [i for i in ids if any(isinstance(r[i], float) for r in rows[:50]) or any(isinstance(r[i], float) for r in want[:50])]
    k = lambda r: (tuple(str(r[i]) for i in ids if i not in fl), tuple(float(r[i] or 0) for i in fl))
    a, b = sorted(rows, key=k), sorted(want, key=k); worst = 0.0; bad = 0; scale = {i: max([abs(float(r[i] or 0)) for r in b] or [1]) or 1 for i in fl}
    for x, y in zip(a, b):
        for i in ids:
            if i in fl:
                if (x[i] is None) != (y[i] is None): bad += 1; continue
                if x[i] is not None: worst = max(worst, abs(float(x[i]) - float(y[i])) / (abs(float(y[i])) if abs(float(y[i])) > 1e-9 * scale[i] else scale[i]))
            elif str(x[i]) != str(y[i]): bad += 1
    return bad, worst
con = connect(); cur = con.cursor(); base = 'LITE_PROBE_' + uuid.uuid4().hex[:12].upper(); q = queue.Queue(); [q.put(n) for n in names]
try:
    for p in used:
        cur.execute(f'CREATE TRANSIENT SCHEMA {base}_{p.upper()}'); cur.execute(f'USE SCHEMA {base}_{p.upper()}')
        for s in sets[p]: cur.execute(s)
    print('tables made', flush=True)
    def work():
        k = connect(); c = k.cursor()
        while True:
            try: n = q.get_nowait()
            except queue.Empty: break
            c.execute(f'USE SCHEMA {base}_{place(n).upper()}'); t = time.time()
            try:
                c.execute(text(n, 'snow2', '"')); qid = c.sfqid; rows = c.fetchall()
                c.execute('SELECT COMPILATION_TIME, EXECUTION_TIME FROM TABLE(INFORMATION_SCHEMA.QUERY_HISTORY_BY_SESSION(RESULT_LIMIT => 50)) WHERE QUERY_ID = %s', (qid,)); a, e = c.fetchone()
                bad, worst = compare(rows, dr[n])
                print('%-15s rows %d / %d, other cells that differ %d, largest relative difference %.2g | Snowflake compile %.1f s, run %.1f s | DuckDB here %.2f s' % (n, len(rows), len(dr[n]), bad, worst, a / 1000, e / 1000, dt[n]), flush=True)
            except Exception as x: print('%-15s after %.0f s: %s' % (n, time.time() - t, re.sub(r'\s+', ' ', str(x))[:260]), flush=True)
        k.close()
    ts = [threading.Thread(target=work) for _ in range(workers)]; [t.start() for t in ts]; [t.join() for t in ts]
finally:
    for p in used: cur.execute(f'DROP SCHEMA IF EXISTS {base}_{p.upper()} CASCADE')
    print('dropped my schemas', flush=True); con.close()
