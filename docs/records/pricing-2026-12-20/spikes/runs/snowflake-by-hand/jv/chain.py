"""Run chains (or plain statements) one at a time and print each one's wall time and every query the session shows for it: chain.py LIMIT SETUP.sql DIR name..."""
import sys, os, uuid, re, time, hashlib
limit, setup, d, names = sys.argv[1], sys.argv[2], sys.argv[3], sys.argv[4:]
sys.argv = ['x', '1', limit, '1', setup, 'none', '--']
here = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
exec(open(os.path.join(here, 'bench.py')).read().rsplit('main()', 1)[0])
con = connect(); cur = con.cursor(); schema = 'LITE_PROBE_' + uuid.uuid4().hex[:12].upper()
cur.execute('CREATE SCHEMA "%s"' % schema)
try:
    cur.execute('USE SCHEMA "%s"' % schema)
    for s in open(setup).read().split(';\n'):
        if s.strip().rstrip(';').strip(): cur.execute(s.strip().rstrip(';'))
    for n in names:
        cur.execute('SELECT CURRENT_TIMESTAMP()'); t0 = cur.fetchone()[0]; t = time.time(); err = ''
        try:
            cur.execute(open(os.path.join(d, n + '.sql')).read()); rows = cur.fetchall()
        except Exception as x:
            rows = []; err = re.sub(r'\s+', ' ', re.sub(r'\(request_id.*?\)', '', str(x)))[:260]
        w = time.time() - t
        key = sorted(repr([('%.9g' % v) if isinstance(v, float) else str(v) for v in r]) for r in rows)
        print('==', n, 'wall %.2f s' % w, 'rows', len(rows), hashlib.md5(''.join(key).encode()).hexdigest()[:10], err)
        cur.execute("SELECT COMPILATION_TIME, EXECUTION_TIME, TOTAL_ELAPSED_TIME, ROWS_PRODUCED, EXECUTION_STATUS, LEFT(REGEXP_REPLACE(QUERY_TEXT, '\\\\s+', ' '), 70), QUERY_TYPE FROM TABLE(INFORMATION_SCHEMA.QUERY_HISTORY_BY_SESSION(RESULT_LIMIT => 60)) WHERE START_TIME > %s AND QUERY_TEXT NOT ILIKE '%%QUERY_HISTORY_BY_SESSION%%' AND QUERY_TEXT <> 'SELECT CURRENT_TIMESTAMP()' ORDER BY START_TIME", (t0,))
        got = cur.fetchall()
        for i, (c, e, tot, r, st, tx, ty) in enumerate(got): print('   %2d compile %6s run %6s all %6s rows %-8s %-8s %s | %s' % (i, c, e, tot, r, st[:8], ty, tx))
finally:
    cur.execute('DROP SCHEMA IF EXISTS "%s"' % schema); con.close()
