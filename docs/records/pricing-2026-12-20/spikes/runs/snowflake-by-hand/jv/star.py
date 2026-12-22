import sys, os, re, json
SF, FORMS, LIM = sys.argv[1], sys.argv[2].split(','), sys.argv[3]
sys.argv = ['x', '1', LIM, '1', '-', '-', '--']
K = '/tmp/claude-0/s/192911261376/scratchpad/once-wt/docs/records/pricing-2026-12-20/scripts/snowflake-compile/bench.py'
exec(open(K).read().rsplit('main()', 1)[0])
con = connect(); cur = con.cursor()
def go(form):
    L, O = f'SNOWFLAKE_SAMPLE_DATA.TPCH_{SF}.LINEITEM', f'SNOWFLAKE_SAMPLE_DATA.TPCH_{SF}.ORDERS'
    lvl = f'SELECT L_ORDERKEY AS O, L_EXTENDEDPRICE::DOUBLE * 2 AS V' + ('' if form == 'today' else ', 1 AS "__d"') + f' FROM {L}'
    src = f'({lvl}) AS A' if form == 'today' else f'({lvl}) UNPIVOT ("__o" FOR "__c" IN ("__d")) AS A'
    q = f'SELECT SUM(A.V), COUNT(*) FROM {src} JOIN {O} AS B ON A.O = B.O_ORDERKEY WHERE B.O_CUSTKEY = 370'
    if form == 'above':
        q = (f'SELECT SUM(J.V), COUNT(*) FROM (SELECT A.V AS V, 1 AS "__d" FROM (SELECT L_ORDERKEY AS O, L_EXTENDEDPRICE::DOUBLE * 2 AS V FROM {L}) AS A'
             f' JOIN {O} AS B ON A.O = B.O_ORDERKEY WHERE B.O_CUSTKEY = 370) UNPIVOT ("__o" FOR "__c" IN ("__d")) AS J')
    try:
        cur.execute(q); qid = cur.sfqid; ans = cur.fetchall()
        cur.execute('SELECT COMPILATION_TIME, EXECUTION_TIME FROM TABLE(INFORMATION_SCHEMA.QUERY_HISTORY_BY_SESSION(RESULT_LIMIT => 50)) WHERE QUERY_ID = %s', (qid,)); c, e = cur.fetchone()
        cur.execute('SELECT OPERATOR_TYPE, OPERATOR_ATTRIBUTES, OPERATOR_STATISTICS FROM TABLE(GET_QUERY_OPERATOR_STATS(%s)) ORDER BY OPERATOR_ID', (qid,))
        ops = [(t, json.loads(a or '{}'), json.loads(s or '{}')) for t, a, s in cur.fetchall()]
        parts = [(a.get('table_name', '?').split('.')[-1], s.get('pruning', {}).get('partitions_scanned'), s.get('pruning', {}).get('partitions_total'), s.get('output_rows')) for t, a, s in ops if t == 'TableScan']
        print(f'{SF:7} {form:6} compile {c/1000:.2f} s, run {e/1000:.2f} s, scans {parts}\n        operators {[(t, s.get("input_rows"), s.get("output_rows")) for t, a, s in ops if t != "TableScan"]}, answer {float(ans[0][0]):.2f} {ans[0][1]}', flush=True)
    except Exception as x:
        print(f'{SF:7} {form:6} {re.sub(r"\(request_id.*", "", str(x))[:160]}', flush=True)
for f in FORMS: go(f)
con.close()
