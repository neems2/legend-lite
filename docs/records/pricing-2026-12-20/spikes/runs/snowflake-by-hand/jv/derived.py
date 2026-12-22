import sys, os, re, json
sys.argv = ['x', '1', '100', '1', '-', '-', '--']
K = '/tmp/claude-0/s/192911261376/scratchpad/once-wt/docs/records/pricing-2026-12-20/scripts/snowflake-compile/bench.py'
exec(open(K).read().rsplit('main()', 1)[0])
con = connect(); cur = con.cursor()
def go(sf, form):
    L, O = f'SNOWFLAKE_SAMPLE_DATA.TPCH_{sf}.LINEITEM', f'SNOWFLAKE_SAMPLE_DATA.TPCH_{sf}.ORDERS'
    lvl = f'SELECT L_ORDERKEY AS O, L_EXTENDEDPRICE::DOUBLE * 2 AS V' + ('' if form == 'today' else ', 1 AS "__d"') + f' FROM {L}'
    src = f'({lvl}) AS A' if form == 'today' else f'({lvl}) UNPIVOT ("__o" FOR "__c" IN ("__d")) AS A'
    q = f'SELECT SUM(A.V) FROM {src} JOIN (SELECT O_ORDERKEY AS K FROM {O}) AS B ON A.O = B.K WHERE B.K = 7' + (' AND A.O = 7' if form == 'kept, filter written' else '')
    try:
        cur.execute(q); qid = cur.sfqid; ans = cur.fetchall()
        cur.execute('SELECT COMPILATION_TIME, EXECUTION_TIME FROM TABLE(INFORMATION_SCHEMA.QUERY_HISTORY_BY_SESSION(RESULT_LIMIT => 50)) WHERE QUERY_ID = %s', (qid,)); c, e = cur.fetchone()
        cur.execute('SELECT OPERATOR_ATTRIBUTES, OPERATOR_STATISTICS FROM TABLE(GET_QUERY_OPERATOR_STATS(%s)) WHERE OPERATOR_TYPE = \'TableScan\'', (qid,))
        parts = [(json.loads(a).get('table_name', '?').split('.')[-1], json.loads(s).get('pruning', {}).get('partitions_scanned'), json.loads(s).get('pruning', {}).get('partitions_total')) for a, s in cur.fetchall()]
        print(f'{sf:7} {form:22} compile {c/1000:.2f} s, run {e/1000:.2f} s, parts {parts}, answer {float(ans[0][0]):.2f}', flush=True)
    except Exception as x:
        print(f'{sf:7} {form:22} {re.sub(r"\(request_id.*", "", str(x))[:160]}', flush=True)
for _ in range(2):
    for f in ('today', 'kept', 'kept, filter written'): go('SF10', f)
for f in ('today', 'kept, filter written', 'kept'): go('SF1000', f)
con.close()
