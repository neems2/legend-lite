"""A query's own time split: stepstats.py QUERY_ID"""
import sys, os, json
qid = sys.argv[1]
sys.argv = ['x', '1', '60', '1']
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'bench.py')).read().rsplit('main()', 1)[0])
con = connect(); cur = con.cursor()
cur.execute("SELECT EXECUTION_TIME_BREAKDOWN, OPERATOR_STATISTICS, OPERATOR_TYPE, OPERATOR_ID FROM TABLE(GET_QUERY_OPERATOR_STATS('%s'))" % qid)
tot = {}
for b, s, t, o in cur.fetchall():
    b = json.loads(b or '{}')
    for k, v in b.items():
        if k != 'overall_percentage': tot[k] = tot.get(k, 0) + float(v) * float(b.get('overall_percentage', 0))
    s = json.loads(s or '{}')
    if s.get('spilling') or (s.get('io') or {}).get('bytes_spilled_local_storage'): print('spill', t, o, s.get('spilling'))
print({k: round(v, 3) for k, v in tot.items()})
cur.execute("SELECT WAREHOUSE_SIZE, COMPILATION_TIME, EXECUTION_TIME, QUEUED_OVERLOAD_TIME, ROWS_PRODUCED, BYTES_SCANNED FROM TABLE(INFORMATION_SCHEMA.QUERY_HISTORY_BY_USER(END_TIME_RANGE_START => DATEADD('minute', -120, CURRENT_TIMESTAMP()), RESULT_LIMIT => 10000)) WHERE QUERY_ID = '%s'" % qid)
print(cur.fetchall())
con.close()
