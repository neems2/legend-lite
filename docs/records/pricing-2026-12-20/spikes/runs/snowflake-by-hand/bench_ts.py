"""EXPLAIN the gallery's statements on Snowflake over its own tables, in a scratch schema dropped at the end.
usage: bench_ts.py ROUNDS LIMIT THREADS out.json dir_a dir_b ... -- name..."""
import sys, os, json, io, csv, time, uuid, threading, queue, re, hashlib, signal
signal.signal(signal.SIGTERM, lambda *a: sys.exit(1))   # so the scratch schema is dropped when a run is cut short
argv = sys.argv[1:]; cut = argv.index('--'); names = argv[cut + 1:]; rounds, limit, threads, out = int(argv[0]), int(argv[1]), int(argv[2]), argv[3]; dirs = argv[4:cut]
sys.argv = ['x', str(rounds), str(limit), str(threads)]
here = os.path.dirname(os.path.abspath(__file__))
exec(open(os.path.join(here, 'bench.py')).read().rsplit('main()', 1)[0])
RUN = os.environ.get('RUN') == '1'
schema = 'LITE_PROBE_' + uuid.uuid4().hex[:12].upper()
con0 = connect(); c0 = con0.cursor()
c0.execute(f'CREATE SCHEMA "{schema}"'); c0.execute(f'USE SCHEMA "{schema}"')
try:
    setup = os.environ.get('SETUP')
    if setup:
        for stmt in open(os.path.join(here, setup)).read().split(';\n'):
            if stmt.strip().rstrip(';').strip(): c0.execute(stmt.strip().rstrip(';'))
    samples = {} if setup else json.load(open(os.path.join(here, 'ts', 'samples.json')))
    for stmt in [] if setup else open(os.path.join(here, 'ts', 'ddl.sql')).read().split(';\n'):
        if stmt.strip().rstrip(';'): c0.execute(stmt.strip().rstrip(';'))
    for sample, text in samples.items():
        rows = [[None if v == '' else v for v in r] for r in list(csv.reader(io.StringIO(text)))[1:] if r]
        first = 'GALLERY_' + sample.upper()
        c0.executemany('INSERT INTO "%s" VALUES (%s)' % (first, ','.join(['%s'] * len(rows[0]))), rows)
        c0.execute('INSERT INTO "MARKETS_%s" SELECT * FROM "%s"' % (sample.upper(), first))
    print('tables loaded in', schema, flush=True)
    q = queue.Queue(); res = {}; lock = threading.Lock()
    for r in range(rounds):
        for n in names:
            for d in dirs: q.put((d, n))
    def work():
        con = connect(); cur = con.cursor(); cur.execute(f'USE SCHEMA "{schema}"')
        while True:
            try: d, n = q.get_nowait()
            except queue.Empty: break
            sql = open(os.path.join(here, d, n + '.sql')).read()
            try:
                cur.execute(('' if RUN else 'EXPLAIN USING TEXT ') + sql); qid = cur.sfqid; rows = cur.fetchall() if RUN else []
                cur.execute("SELECT COMPILATION_TIME, EXECUTION_TIME FROM TABLE(INFORMATION_SCHEMA.QUERY_HISTORY_BY_SESSION(RESULT_LIMIT => 50)) WHERE QUERY_ID = %s", (qid,))
                c = cur.fetchone()
                rows = [tuple(('%.9g' % v) if isinstance(v, float) else str(v) for v in r) for r in rows]
                item = [c[0], c[1], len(rows), hashlib.md5(repr(sorted(rows)).encode()).hexdigest()[:10]]
            except Exception as x: item = [None, None, 0, re.sub(r'\(request_id.*', '', str(x).replace('\n', ' '))[:220]]
            with lock:
                res.setdefault(n, {}).setdefault(d, []).append(item)
                if os.environ.get('PROGRESS'): print('  ', n, d, item, flush=True)
        con.close()
    ts = [threading.Thread(target=work, daemon=True) for _ in range(min(threads, q.qsize()))]
    [t.start() for t in ts]; [t.join() for t in ts]
finally:
    c0.execute(f'DROP SCHEMA IF EXISTS "{schema}"'); con0.close(); print('dropped', schema, flush=True)
json.dump(res, open(out, 'w'))
def best(xs): v = [x[0] for x in xs if x[0] is not None]; return min(v) if v else None
tot = {d: 0 for d in dirs}
for n in names:
    for d in dirs: tot[d] += best(res[n][d]) or 0
order = sorted(names, key=lambda n: -(best(res[n][dirs[0]]) or 10**9))
for n in order[:int(os.environ.get('SHOW', '25'))]:
    print(n, ' '.join('%s: %s ms%s' % (d, best(res[n][d]), (' ran %s rows %d %s' % (min(x[1] or 0 for x in res[n][d]), res[n][d][0][2], res[n][d][0][3])) if RUN or best(res[n][d]) is None else '') for d in dirs))
print('TOTAL', {d: round(t / 1000, 1) for d, t in tot.items()}, 'failed', {d: sum(best(res[n][d]) is None for n in names) for d in dirs})
if RUN: print('answers differ:', [n for n in names if len({res[n][d][0][3] for d in dirs}) > 1])
