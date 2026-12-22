"""My probe statements of the last N minutes: state, compile and run seconds, first characters. hist.py MINUTES [filter]"""
import sys, os
mins = int(sys.argv[1]); want = sys.argv[2] if len(sys.argv) > 2 else ''
sys.argv = ['x', '1', '60', '1']
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'bench.py')).read().rsplit('main()', 1)[0])
con = connect(); cur = con.cursor()
cur.execute("SELECT QUERY_ID, EXECUTION_STATUS, COMPILATION_TIME, EXECUTION_TIME, LENGTH(QUERY_TEXT), START_TIME, ERROR_MESSAGE FROM TABLE(INFORMATION_SCHEMA.QUERY_HISTORY_BY_USER(END_TIME_RANGE_START => DATEADD('minute', -%d, CURRENT_TIMESTAMP()), RESULT_LIMIT => 10000)) WHERE QUERY_TAG LIKE 'lite%%' AND LENGTH(QUERY_TEXT) > 1500 AND CONTAINS(QUERY_TEXT, '%s') AND NOT QUERY_TEXT ILIKE 'INSERT%%' ORDER BY START_TIME" % (mins, want))
for r in cur.fetchall(): print(r[0], r[1], 'compile %.1f run %.1f s' % ((r[2] or 0) / 1000, (r[3] or 0) / 1000), r[4], str(r[5])[11:19], (r[6] or '')[:120])
con.close()
