import sys, os, re, json, threading
FORMS = sys.argv[1].split(','); SF = 'SF10'
sys.argv = ['x', '1', '45', '1', '-', '-', '--']
K = '/tmp/claude-0/s/192911261376/scratchpad/once-wt/docs/records/pricing-2026-12-20/scripts/snowflake-compile/bench.py'
exec(open(K).read().rsplit('main()', 1)[0])
L, O = f'SNOWFLAKE_SAMPLE_DATA.TPCH_{SF}.LINEITEM', f'SNOWFLAKE_SAMPLE_DATA.TPCH_{SF}.ORDERS'
f = lambda v: '(' + ' + '.join(f'LN(1 + ABS({v} + {i}))' for i in range(1, 13)) + ') / 12'
WALL = {'today': ('', ''), 'unpivot': (', 1 AS "__d"', ' UNPIVOT ("__o" FOR "__c" IN ("__d"))'),
        'flatten': (', ARRAY_CONSTRUCT(1) AS "__d"', None), 'split': (', \'a\' AS "__d"', None), 'asof': (', 1 AS "__d"', None),
        'generator': ('', None), 'directed': ('', None)}
def wrap(form, sel, name):
    if form == 'flatten': return f'({sel}) AS {name} CROSS JOIN LATERAL FLATTEN(INPUT => {name}."__d") AS X{name}'
    if form == 'split': return f'({sel}) AS {name} CROSS JOIN LATERAL SPLIT_TO_TABLE({name}."__d", \',\') AS X{name}'
    if form == 'asof': return f'({sel}) AS {name} ASOF JOIN (SELECT 0 AS Z) AS X{name} MATCH_CONDITION ({name}."__d" >= X{name}.Z)'
    if form == 'generator': return f'({sel}) AS {name} CROSS JOIN TABLE(GENERATOR(ROWCOUNT => 1)) AS X{name}'
    if form == 'directed': return f'({sel}) AS {name} INNER DIRECTED JOIN (SELECT 1 AS Z) AS X{name} ON TRUE'
    return f'({sel}){WALL[form][1]} AS {name}'
def text(form):
    e = WALL[form.split('+')[0]][0]; w = form.split('+')[0]
    if form.endswith('+first'):   # the join below every wall
        src = f'{L} AS T JOIN {O} AS B ON T.L_ORDERKEY = B.O_ORDERKEY WHERE B.O_CUSTKEY = 370'
        s = f'SELECT T.L_ORDERKEY AS K, {f("T.L_EXTENDEDPRICE::DOUBLE")} AS V{e} FROM {src}'
    else:
        s = f'SELECT T.L_ORDERKEY AS K, {f("T.L_EXTENDEDPRICE::DOUBLE")} AS V{e} FROM {L} AS T'
    for i in range(1, 4):
        s = f'SELECT A{i}.K AS K, {f(f"A{i}.V")} AS V{e} FROM {wrap(w, s, f"A{i}")}'
    if form.endswith('+first'): return f'SELECT SUM(A9.V), COUNT(*) FROM {wrap(w, s, "A9")}'
    return f'SELECT SUM(A9.V), COUNT(*) FROM {wrap(w, s, "A9")} JOIN {O} AS B ON A9.K = B.O_ORDERKEY WHERE B.O_CUSTKEY = 370'
def go(form):
    con = connect(); cur = con.cursor()
    try:
        cur.execute(text(form)); qid = cur.sfqid; ans = cur.fetchall()
        cur.execute('SELECT COMPILATION_TIME, EXECUTION_TIME FROM TABLE(INFORMATION_SCHEMA.QUERY_HISTORY_BY_SESSION(RESULT_LIMIT => 50)) WHERE QUERY_ID = %s', (qid,)); c, e = cur.fetchone()
        cur.execute("SELECT OPERATOR_ATTRIBUTES, OPERATOR_STATISTICS FROM TABLE(GET_QUERY_OPERATOR_STATS(%s)) WHERE OPERATOR_TYPE = 'TableScan'", (qid,))
        rows = {json.loads(a).get('table_name', '?').split('.')[-1]: json.loads(s).get('output_rows') for a, s in cur.fetchall()}
        print(f'{form:16} compile {c/1000:6.2f} s, run {e/1000:5.2f} s, rows out of LINEITEM {rows.get("LINEITEM")}, answer {float(ans[0][0]):.6f} {ans[0][1]}', flush=True)
    except Exception as x:
        print(f'{form:16} {re.sub(r"\(request_id.*", "", str(x))[:150]}', flush=True)
    con.close()
ts = [threading.Thread(target=go, args=(x,)) for x in FORMS]
[t.start() for t in ts]; [t.join() for t in ts]
