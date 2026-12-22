"""Run statements one at a time in their own scratch schema and print each one's plan: iso.py LIMIT SETUP.sql DIR MIN_ROWS name..."""
import sys, os, json, uuid, re
limit, setup, d, minrows, names = sys.argv[1], sys.argv[2], sys.argv[3], int(sys.argv[4]), sys.argv[5:]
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
        try:
            cur.execute(open(os.path.join(d, n + '.sql')).read()); q = cur.sfqid; rows = cur.fetchall()
        except Exception as x:
            print('==', n, 'FAILED', re.sub(r'\s+', ' ', str(x))[:160]); continue
        cur.execute('SELECT COMPILATION_TIME, EXECUTION_TIME FROM TABLE(INFORMATION_SCHEMA.QUERY_HISTORY_BY_SESSION(RESULT_LIMIT => 50)) WHERE QUERY_ID = %s', (q,))
        c, e = cur.fetchone(); print('==', n, 'compile', c, 'run', e, 'rows', len(rows), str(rows[0])[:80] if rows else '')
        cur.execute("SELECT OPERATOR_ID, PARENT_OPERATORS, OPERATOR_TYPE, OPERATOR_STATISTICS, EXECUTION_TIME_BREAKDOWN, OPERATOR_ATTRIBUTES FROM TABLE(GET_QUERY_OPERATOR_STATS('%s')) ORDER BY 1" % q)
        for i, par, t, st, b, at in cur.fetchall():
            st = json.loads(st or '{}'); b = json.loads(b or '{}'); at = json.loads(at or '{}'); p = float(b.get('overall_percentage', 0) or 0)
            ro, ri = st.get('output_rows') or 0, st.get('input_rows') or 0
            if max(ro, ri) >= minrows: print('  %3s <- %-9s %-16s in %-10s out %-10s %3.0f%% %s' % (i, json.loads(par) if par else '', t, ri, ro, 100 * p, str(at.get('equality_join_condition') or at.get('additional_join_condition') or at.get('table_name') or at.get('filter_condition') or '')[:110]))
finally:
    cur.execute('DROP SCHEMA IF EXISTS "%s"' % schema); con.close()
