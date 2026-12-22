import sys, os
sys.argv = ['x', '1', '60', '1'] + sys.argv[1:]
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'bench.py')).read().rsplit('main()', 1)[0])
con = connect(); cur = con.cursor()
cur.execute("SELECT DISTINCT REGEXP_SUBSTR(QUERY_TEXT, 'LITE_PROBE_[0-9A-F]{12}') FROM TABLE(INFORMATION_SCHEMA.QUERY_HISTORY_BY_USER(END_TIME_RANGE_START => DATEADD('minute', -90, CURRENT_TIMESTAMP()), RESULT_LIMIT => 10000)) WHERE QUERY_TAG = 'lite once-per-row check' AND QUERY_TEXT ILIKE 'CREATE SCHEMA%'")
made = {r[0] for r in cur.fetchall() if r[0]}
cur.execute("SELECT SCHEMA_NAME, CREATED FROM INFORMATION_SCHEMA.SCHEMATA WHERE SCHEMA_NAME LIKE 'LITE\\\\_PROBE\\\\_%' ESCAPE '\\\\'")
there = {r[0]: r[1] for r in cur.fetchall()}
print('made by my runs in the last 90 minutes:', sorted(made)); print('still there:', {k: str(v) for k, v in there.items()})
for s in sorted(made & set(there)):
    if 'drop' in sys.argv: cur.execute('DROP SCHEMA "%s"' % s); print('dropped my own', s)
con.close()
