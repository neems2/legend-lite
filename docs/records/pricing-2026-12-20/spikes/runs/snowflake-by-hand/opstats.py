"""The steps of my own last runs of a statement holding a text: opstats.py 'text in the query' [n]"""
import sys, os, json
want = sys.argv[1]; n = int(sys.argv[2]) if len(sys.argv) > 2 else 1
sys.argv = ['x', '1', '60', '1']
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'bench.py')).read().rsplit('main()', 1)[0])
con = connect(); cur = con.cursor()
cur.execute("SELECT QUERY_ID, COMPILATION_TIME, EXECUTION_TIME, WAREHOUSE_SIZE, LENGTH(QUERY_TEXT), START_TIME FROM TABLE(INFORMATION_SCHEMA.QUERY_HISTORY_BY_USER(END_TIME_RANGE_START => DATEADD('minute', -180, CURRENT_TIMESTAMP()), RESULT_LIMIT => 10000)) WHERE CONTAINS(QUERY_TEXT, %s) AND EXECUTION_STATUS = 'SUCCESS' AND QUERY_TEXT ILIKE 'SELECT%%' AND NOT CONTAINS(QUERY_TEXT, 'QUERY_HISTORY') ORDER BY START_TIME DESC LIMIT %s", (want, n))
for q, c, e, size, ln, at in cur.fetchall():
    print(q, 'compile', c, 'run', e, size, 'chars', ln, at)
    cur.execute("SELECT OPERATOR_ID, OPERATOR_TYPE, OPERATOR_STATISTICS:input_rows, OPERATOR_STATISTICS:output_rows, EXECUTION_TIME_BREAKDOWN:overall_percentage FROM TABLE(GET_QUERY_OPERATOR_STATS('%s')) ORDER BY 1" % q)
    for r in cur.fetchall(): print('   ', r)
con.close()
