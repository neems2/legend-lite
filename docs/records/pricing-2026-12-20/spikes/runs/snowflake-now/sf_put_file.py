"""Writes scripts/snowflake-by-hand/american-put.sql and runs it as written, for one trade and for ten, against DuckDB's answers to the better program."""
import sys, re, time, math, uuid
import duckdb
sys.argv = ['x', '1', '100', '1']
S = '/tmp/claude-0/s/192911261376/scratchpad'
g = {}; exec(open(S + '/probe/sfb/bench.py').read().rsplit('main()', 1)[0], g)
trades = [(i, 80.0 + 40.0 * i / 99) for i in range(100)]
d = duckdb.connect(); d.execute("CREATE TABLE trades (trade INTEGER NOT NULL, k DOUBLE NOT NULL)"); d.execute('INSERT INTO trades VALUES ' + ', '.join('(%d, %r)' % t for t in trades)); d.execute('CREATE TABLE one AS SELECT 1 AS x')
want = dict(d.execute(open(S + '/better/pure/puts_rows.sql').read()).fetchall())
n = 1000; dt = 1.0 / n; dx = 0.3 * math.sqrt(dt); pu = 0.5 + 0.5 * ((0.05 - 0.02 - 0.5 * 0.09) * dt) / dx; disc = math.exp(-0.05 * dt)
sql = f'''-- American puts on a tree, as one fold a trade: spot 100, volatility 0.3, rate 0.05, dividend yield 0.02, one year,
-- 1,000 steps. t(trade INT, k DOUBLE) holds each trade's strike. The fold carries one step's list of [the option's value,
-- the stock's price], because the inner lambda cannot read `s` to work the price out. A step pairs each element with the
-- next one ($1 and $2) and works both back.
SELECT trade,
  GET(GET(REDUCE(
    ARRAY_GENERATE_RANGE(0, 1000),
    TRANSFORM(ARRAY_GENERATE_RANGE(0, 1001), l INT -> ARRAY_CONSTRUCT(
      GREATEST(k - 100 * EXP((2 * l - 1000) * {dx!r}::DOUBLE), 0::DOUBLE),
      100 * EXP((2 * l - 1000) * {dx!r}::DOUBLE))),
    (v ARRAY, s INT) -> TRANSFORM(ARRAYS_ZIP(ARRAY_SLICE(v, 0, 1000 - s), ARRAY_SLICE(v, 1, 1001 - s)), e OBJECT -> ARRAY_CONSTRUCT(
      GREATEST(
        k - GET(GET(e, '$1'), 1)::DOUBLE * {math.exp(dx)!r}::DOUBLE,
        {disc * pu!r}::DOUBLE * GET(GET(e, '$2'), 0)::DOUBLE + {disc * (1 - pu)!r}::DOUBLE * GET(GET(e, '$1'), 0)::DOUBLE),
      GET(GET(e, '$1'), 1)::DOUBLE * {math.exp(dx)!r}::DOUBLE))
  ), 0), 0)::DOUBLE AS value
FROM t
'''
open(S + '/pr404-wt/docs/records/pricing-2026-12-20/scripts/snowflake-by-hand/american-put.sql', 'w').write(sql); print(sql)
con = g['connect'](); cur = con.cursor(); sc = 'LITE_PROBE_' + uuid.uuid4().hex[:12].upper(); cur.execute('CREATE TRANSIENT SCHEMA ' + sc); cur.execute('USE SCHEMA ' + sc)
try:
    for m in (1, 10):
        cur.execute('CREATE OR REPLACE TABLE t AS SELECT column1::INT AS trade, column2::DOUBLE AS k FROM VALUES ' + ', '.join('(%d, %r)' % t for t in trades[50:50 + m]))
        cur.execute(sql); qid = cur.sfqid; rows = cur.fetchall()
        cur.execute('SELECT COMPILATION_TIME, EXECUTION_TIME FROM TABLE(INFORMATION_SCHEMA.QUERY_HISTORY_BY_SESSION(RESULT_LIMIT => 50)) WHERE QUERY_ID = %s', (qid,)); a, e = cur.fetchone()
        print('%3d trades: compile %.1f s, run %.1f s, largest relative difference %.1e' % (m, a / 1000, e / 1000, max(abs(v - want[k]) / want[k] for k, v in rows)), flush=True)
finally: cur.execute('DROP SCHEMA ' + sc + ' CASCADE'); print('dropped', sc); con.close()
