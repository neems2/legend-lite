"""ckey.py SF LIMIT: a join's key computed inside the level: does the join's filter still reach the table, today and with the wall"""
import sys, os, re, json
SF, LIM = sys.argv[1], sys.argv[2]
sys.argv = ['x', '1', LIM, '1', '-', '-', '--']
K = '/tmp/claude-0/s/192911261376/scratchpad/once-wt/docs/records/pricing-2026-12-20/scripts/snowflake-compile/bench.py'
exec(open(K).read().rsplit('main()', 1)[0])
con = connect(); cur = con.cursor()
L, O = f'SNOWFLAKE_SAMPLE_DATA.TPCH_{SF}.LINEITEM', f'SNOWFLAKE_SAMPLE_DATA.TPCH_{SF}.ORDERS'
KEYS = {'plain': 'L_ORDERKEY', 'plus one': 'L_ORDERKEY + 1 - 1', 'a CASE': 'CASE WHEN L_QUANTITY > 0 THEN L_ORDERKEY ELSE L_PARTKEY END', 'of two tables': None}
for name, k in KEYS.items():
    for wall in (False, True):
        if k is None:
            # the key is computed from two joined tables' columns
            lv = f'SELECT L.L_ORDERKEY + N.N_NATIONKEY AS O, L.L_EXTENDEDPRICE::DOUBLE * 2 AS V' + (', 1 AS "__d"' if wall else '') + f" FROM {L} L JOIN SNOWFLAKE_SAMPLE_DATA.TPCH_{SF}.NATION N ON L.L_LINENUMBER = N.N_NATIONKEY"
        else:
            lv = f'SELECT {k} AS O, L_EXTENDEDPRICE::DOUBLE * 2 AS V' + (', 1 AS "__d"' if wall else '') + f' FROM {L}'
        src = f'({lv}) UNPIVOT ("__o" FOR "__c" IN ("__d")) AS A' if wall else f'({lv}) AS A'
        q = f'SELECT SUM(A.V), COUNT(*) FROM {src} JOIN {O} AS B ON A.O = B.O_ORDERKEY WHERE B.O_CUSTKEY = 370'
        try:
            cur.execute(q); qid = cur.sfqid; ans = cur.fetchall()
            cur.execute('SELECT COMPILATION_TIME, EXECUTION_TIME FROM TABLE(INFORMATION_SCHEMA.QUERY_HISTORY_BY_SESSION(RESULT_LIMIT => 50)) WHERE QUERY_ID = %s', (qid,)); c, e = cur.fetchone()
            cur.execute('SELECT OPERATOR_TYPE, OPERATOR_ATTRIBUTES, OPERATOR_STATISTICS FROM TABLE(GET_QUERY_OPERATOR_STATS(%s)) ORDER BY OPERATOR_ID', (qid,))
            ops = [(t, json.loads(a or '{}'), json.loads(s or '{}')) for t, a, s in cur.fetchall()]
            parts = [(a.get('table_name', '?').split('.')[-1], s.get('pruning', {}).get('partitions_scanned'), s.get('pruning', {}).get('partitions_total'), s.get('output_rows')) for t, a, s in ops if t == 'TableScan']
            print(f'{SF:6} key {name:14} {"wall " if wall else "today"} compile {c/1000:.2f} s, run {e/1000:6.2f} s, scans {parts}\n           joins {[(t, a.get("equality_join_condition"), s.get("input_rows"), s.get("output_rows")) for t, a, s in ops if "Join" in t]} answer {ans[0][1]}', flush=True)
        except Exception as x:
            print(f'{SF:6} key {name:14} {"wall " if wall else "today"} {re.sub(r"\(request_id.*", "", str(x))[:140]}', flush=True)
con.close()
