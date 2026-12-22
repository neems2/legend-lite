"""profile_compile.py ROUNDS THREADS program...: how long Snowflake compiles each better program cut after each of its shared parts (every column of that
part read), and whole. EXPLAIN only, over the small book; least of the rounds."""
import sys, os, re, uuid, time, threading, queue
rounds, threads, names = int(sys.argv[1]), int(sys.argv[2]), sys.argv[3:]
sys.argv = ['x', '1', '200', '1']
S = '/tmp/claude-0/s/192911261376/scratchpad'
exec(open(S + '/probe/sfb/bench.py').read().rsplit('main()', 1)[0])
exec(open(S + '/better/stored_calendar.py').read().split('def closing', 1)[1].join(['def closing', '']).split('TOTAL =')[0])
stm = [s.strip().rstrip(';') for s in open(f'{S}/probe/sfb/jv/hand/setup_par.sql').read().split(';\n') if s.strip().rstrip(';').strip()]
jobs = []
for n in names:
    q = open(f'{S}/better/snow2/{n}.sql').read(); ps, rest = parts(q)
    for k in range(1, len(ps) + 1): jobs.append((n, k, 'WITH ' + ', '.join('"%s" AS (%s)' % p for p in ps[:k]) + ' SELECT * FROM "%s"' % ps[k - 1][0], ps[k - 1][0], len(ps[k - 1][1]), sorted(set(re.findall(r'__let(\d+)', ps[k - 1][1])), key=int), len(re.findall(r'\bJOIN\b', ps[k - 1][1]))))
    jobs.append((n, 99, q, 'whole', len(rest), sorted(set(re.findall(r'__let(\d+)', rest)), key=int), len(re.findall(r'\bJOIN\b', rest))))
con = connect(); cur = con.cursor(); sc = 'LITE_PROBE_' + uuid.uuid4().hex[:12].upper(); cur.execute('CREATE TRANSIENT SCHEMA ' + sc); cur.execute('USE SCHEMA ' + sc)
res = {}; q = queue.Queue()
for r in range(rounds): [q.put(j) for j in jobs]
def work():
    k = connect(); c = k.cursor(); c.execute('USE SCHEMA ' + sc)
    while True:
        try: j = q.get_nowait()
        except queue.Empty: break
        try:
            c.execute('EXPLAIN USING TEXT ' + j[2]); qid = c.sfqid; c.fetchall()
            c.execute('SELECT COMPILATION_TIME FROM TABLE(INFORMATION_SCHEMA.QUERY_HISTORY_BY_SESSION(RESULT_LIMIT => 50)) WHERE QUERY_ID = %s', (qid,)); res.setdefault(j[:2], []).append(c.fetchone()[0] / 1000)
        except Exception as x: res.setdefault(j[:2], []).append(-1.0); print(j[0], j[3], re.sub(r'\s+', ' ', str(x))[:160])
    k.close()
try:
    for s in stm: cur.execute(s)
    ts = [threading.Thread(target=work) for _ in range(threads)]; [t.start() for t in ts]; [t.join() for t in ts]
    for j in jobs: print('%-10s %-8s %6d chars, %2d joins, reads %-22s compile %5.1f s' % (j[0], j[3], j[4], j[6], ','.join(j[5]), min(res[j[:2]])), flush=True)
finally: cur.execute('DROP SCHEMA ' + sc + ' CASCADE'); print('dropped', sc); con.close()
