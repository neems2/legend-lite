"""heldout.py: the better programs (written for DuckDB by another session after #429's rule was fixed) on Snowflake over 100,002 swaps, with the rule's
levels and with them taken out of the text (the UNPIVOT and its constant), and where the swaps' running time goes."""
import sys, re, uuid, time, threading
sys.argv = ['x', '1', '150', '1']
S = '/tmp/claude-0/s/192911261376/scratchpad'
exec(open(S + '/probe/sfb/bench.py').read().rsplit('main()', 1)[0])
stm = [s.strip().rstrip(';') for s in open(f'{S}/probe/sfb/jv/hand/setup_big.sql').read().split(';\n') if s.strip().rstrip(';').strip()]
def off(q):
    q2 = re.sub(r'\)\s*UNPIVOT INCLUDE NULLS \("__o" FOR "__c" IN \("__d"\)\) AS', ') AS', q); return q2.replace('1 AS "__d", ', '')
con = connect(); cur = con.cursor(); sc = 'LITE_PROBE_' + uuid.uuid4().hex[:12].upper(); cur.execute('CREATE TRANSIENT SCHEMA ' + sc); cur.execute('USE SCHEMA ' + sc)
def go(c, n, label, q):
    t = time.time()
    try:
        c.execute('SELECT COUNT(*) FROM (' + q + ') AS x'); qid = c.sfqid; r = c.fetchall()
        c.execute('SELECT COMPILATION_TIME, EXECUTION_TIME FROM TABLE(INFORMATION_SCHEMA.QUERY_HISTORY_BY_SESSION(RESULT_LIMIT => 50)) WHERE QUERY_ID = %s', (qid,)); a, e = c.fetchone()
        print('%-10s %-14s compile %5.1f s, run %5.1f s  %s' % (n, label, a / 1000, e / 1000, r[0]), flush=True); return qid
    except Exception as x: print('%-10s %-14s after %.0f s: %s' % (n, label, time.time() - t, re.sub(r'\s+', ' ', str(x))[:150]), flush=True)
try:
    for s in stm: cur.execute(s)
    print('tables made', flush=True)
    names = ['swaps', 'deltas', 'scenarios', 'european', 'asian']
    def one(n):
        k = connect(); c = k.cursor(); c.execute('USE SCHEMA ' + sc); q = open(f'{S}/better/snow2/{n}.sql').read(); o = off(q); assert 'UNPIVOT' not in o and '__d"' not in o, n
        go(c, n, 'rule out', o); k.close()
    ts = [threading.Thread(target=one, args=(n,)) for n in names]; [t.start() for t in ts]; [t.join() for t in ts]
    for n in names: qid = go(cur, n, 'as lite writes', open(f'{S}/better/snow2/{n}.sql').read()); q0 = qid if n == 'swaps' else q0
    cur.execute("SELECT OPERATOR_TYPE, COUNT(*), SUM(OPERATOR_STATISTICS:output_rows::NUMBER), ROUND(SUM(EXECUTION_TIME_BREAKDOWN:overall_percentage::FLOAT) * 100, 1) p FROM TABLE(GET_QUERY_OPERATOR_STATS('%s')) GROUP BY 1 ORDER BY p DESC NULLS LAST LIMIT 9" % q0)
    print('where the swaps\' run goes:'); [print('  ', r) for r in cur.fetchall()]
finally: cur.execute('DROP SCHEMA ' + sc + ' CASCADE'); print('dropped', sc); con.close()
