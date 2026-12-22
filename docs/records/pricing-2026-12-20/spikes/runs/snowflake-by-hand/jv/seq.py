"""Run statement lists (split by a line '--;;') one list at a time, each list's statements in order in one session: seq.py LIMIT SETUP.sql DIR name... ; prints each list's wall time, then every statement's own compile and run"""
import sys, os, uuid, re, time, hashlib, json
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
        ids = []; t = time.time(); err = ''; rows = []; at = []
        for s in open(os.path.join(d, n + '.sql')).read().split('\n--;;\n'):
            t1 = time.time()
            try: cur.execute(s); ids.append(cur.sfqid)
            except Exception as x: err = re.sub(r'\s+', ' ', re.sub(r'\(request_id.*?\)', '', str(x)))[:260]; break
            at.append(time.time() - t1)
        if not err: rows = cur.fetchall()
        w = time.time() - t
        key = sorted(repr([('%.9g' % v) if isinstance(v, float) else str(v) for v in r]) for r in rows)
        print('==', n, 'wall %.2f s' % w, 'rows', len(rows), hashlib.md5(''.join(key).encode()).hexdigest()[:10], err)
        for i, q in enumerate(ids):
            cur.execute("SELECT COMPILATION_TIME, EXECUTION_TIME, ROWS_PRODUCED, LEFT(REGEXP_REPLACE(QUERY_TEXT, '\\\\s+', ' '), 60) FROM TABLE(INFORMATION_SCHEMA.QUERY_HISTORY_BY_SESSION(RESULT_LIMIT => 100)) WHERE QUERY_ID = %s", (q,))
            c, e, r, tx = cur.fetchone(); print('   compile %6s run %6s wall %5.2f rows %-8s | %s' % (c, e, at[i], r, tx))
            if os.environ.get('PLAN') and e >= int(os.environ['PLAN']):
                cur.execute("SELECT OPERATOR_ID, PARENT_OPERATORS, OPERATOR_TYPE, OPERATOR_STATISTICS, EXECUTION_TIME_BREAKDOWN, OPERATOR_ATTRIBUTES FROM TABLE(GET_QUERY_OPERATOR_STATS('%s')) ORDER BY 1" % q)
                for o, par, ty, st, b, a in cur.fetchall():
                    st = json.loads(st or '{}'); b = json.loads(b or '{}'); a = json.loads(a or '{}'); p = float(b.get('overall_percentage', 0) or 0)
                    if p >= 0.02 or (st.get('output_rows') or 0) >= 1000000: print('       %3s <- %-8s %-18s in %-9s out %-9s %3.0f%%  %s' % (o, json.loads(par) if par else '', ty, st.get('input_rows'), st.get('output_rows'), 100 * p, ' '.join('%s %.0f%%' % (k.replace('_percentage', ''), 100 * float(v)) for k, v in b.items() if k != 'overall_percentage' and float(v or 0) >= 0.01)), str(a.get('equality_join_condition') or '')[:60])
        if os.environ.get('SHOW'): [print('     ', r) for r in rows[:int(os.environ['SHOW'])]]
finally:
    cur.execute('DROP SCHEMA IF EXISTS "%s"' % schema); con.close()
