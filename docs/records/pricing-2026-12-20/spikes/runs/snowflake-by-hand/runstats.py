"""Run statements on Snowflake and print the time of each and the partitions each scan read. usage: runstats.py LIMIT_SECONDS sql..."""
import sys, os, json, time
limit = int(sys.argv[1]); stmts = sys.argv[2:]
sys.argv = ['x', '1', '60', '1']
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'bench.py')).read().rsplit('main()', 1)[0])
con = connect(); cur = con.cursor()
cur.execute("ALTER SESSION SET USE_CACHED_RESULT = FALSE"); cur.execute("ALTER SESSION SET STATEMENT_TIMEOUT_IN_SECONDS = %d" % limit)
cur.execute("SELECT CURRENT_WAREHOUSE()"); wh = cur.fetchone()[0]
for s in stmts:
    try:
        t = time.time(); cur.execute(s); rows = cur.fetchall(); took = time.time() - t; q = cur.sfqid
        cur.execute("SELECT OPERATOR_TYPE, OPERATOR_STATISTICS:pruning:partitions_scanned, OPERATOR_STATISTICS:pruning:partitions_total, OPERATOR_STATISTICS:input_rows, OPERATOR_STATISTICS:output_rows FROM TABLE(GET_QUERY_OPERATOR_STATS('%s')) ORDER BY OPERATOR_ID" % q)
        ops = cur.fetchall()
        cur.execute("SELECT COMPILATION_TIME, EXECUTION_TIME FROM TABLE(INFORMATION_SCHEMA.QUERY_HISTORY_BY_SESSION(RESULT_LIMIT => 50)) WHERE QUERY_ID = '%s'" % q)
        c = cur.fetchone()
        print('%.2f s (compile, run ms %s)' % (took, c), str(rows[:2])[:100], [(o[0], o[1], o[2]) if o[1] is not None else (o[0], o[3], o[4]) for o in ops])
    except Exception as x:
        print('RAISE', s[:120], str(x)[:200])
con.close()
