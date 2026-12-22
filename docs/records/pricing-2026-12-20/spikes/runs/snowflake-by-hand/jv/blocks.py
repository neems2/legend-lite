"""blocks.py SF10|SF1000 LIMIT_S [shape,...]: what else a wall stops, beside a join's filter: each shape as today and with the wall"""
import sys, os, re, json
SF, LIM = sys.argv[1], sys.argv[2]; ONLY = sys.argv[3].split(',') if len(sys.argv) > 3 else None
sys.argv = ['x', '1', LIM, '1', '-', '-', '--']
K = '/tmp/claude-0/s/192911261376/scratchpad/once-wt/docs/records/pricing-2026-12-20/scripts/snowflake-compile/bench.py'
exec(open(K).read().rsplit('main()', 1)[0])
con = connect(); cur = con.cursor()
L, O = f'SNOWFLAKE_SAMPLE_DATA.TPCH_{SF}.LINEITEM', f'SNOWFLAKE_SAMPLE_DATA.TPCH_{SF}.ORDERS'
def lvl(wall, extra=''):
    s = f'SELECT L_ORDERKEY AS O, L_SHIPDATE AS D, L_EXTENDEDPRICE::DOUBLE * 2 AS V{extra}' + (', 1 AS "__d"' if wall else '') + f' FROM {L}'
    return f'({s}) UNPIVOT ("__o" FOR "__c" IN ("__d")) AS A' if wall else f'({s}) AS A'
SHAPES = {
 'limit': lambda w: f'SELECT A.O, A.V FROM {lvl(w)} LIMIT 10',
 'top by a table column': lambda w: f'SELECT A.O, A.V FROM {lvl(w)} ORDER BY A.O LIMIT 10',
 'top by a computed column': lambda w: f'SELECT A.O, A.V FROM {lvl(w)} ORDER BY A.V DESC LIMIT 10',
 'filter on a plain column': lambda w: f"SELECT SUM(A.V) FROM {lvl(w)} WHERE A.O = 7",
 'filter on a column cast in the level': lambda w: f"SELECT SUM(A.V) FROM {lvl(w, ', L_ORDERKEY::NUMBER(20,0) + 0 AS K')} WHERE A.K = 7",
 'filter on a month computed in the level': lambda w: f"SELECT SUM(A.V) FROM {lvl(w, chr(44) + ' DATE_TRUNC(' + chr(39) + 'month' + chr(39) + ', L_SHIPDATE) AS M')} WHERE A.M = '1995-03-01'",
 'in a subquery': lambda w: f'SELECT SUM(A.V) FROM {lvl(w)} WHERE A.O IN (SELECT O_ORDERKEY FROM {O} WHERE O_CUSTKEY = 370)',
 'exists': lambda w: f'SELECT SUM(A.V) FROM {lvl(w)} WHERE EXISTS (SELECT 1 FROM {O} B WHERE B.O_ORDERKEY = A.O AND B.O_CUSTKEY = 370)',
}
for name, make in SHAPES.items():
    if ONLY and name not in ONLY: continue
    for wall in (False, True):
        try:
            cur.execute(make(wall)); qid = cur.sfqid; cur.fetchall()
            cur.execute('SELECT COMPILATION_TIME, EXECUTION_TIME FROM TABLE(INFORMATION_SCHEMA.QUERY_HISTORY_BY_SESSION(RESULT_LIMIT => 50)) WHERE QUERY_ID = %s', (qid,)); c, e = cur.fetchone()
            cur.execute('SELECT OPERATOR_TYPE, OPERATOR_ATTRIBUTES, OPERATOR_STATISTICS FROM TABLE(GET_QUERY_OPERATOR_STATS(%s)) ORDER BY OPERATOR_ID', (qid,))
            ops = [(t, json.loads(a or '{}'), json.loads(s or '{}')) for t, a, s in cur.fetchall()]
            parts = [(a.get('table_name', '?').split('.')[-1], s.get('pruning', {}).get('partitions_scanned'), s.get('pruning', {}).get('partitions_total'), s.get('output_rows')) for t, a, s in ops if t == 'TableScan']
            print(f'{SF:6} {name:40} {"wall " if wall else "today"} compile {c/1000:.2f} s, run {e/1000:6.2f} s, scans {parts}', flush=True)
        except Exception as x:
            print(f'{SF:6} {name:40} {"wall " if wall else "today"} {re.sub(r"\(request_id.*", "", str(x))[:140]}', flush=True)
con.close()
