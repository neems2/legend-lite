import sys, os, re
sys.argv = ['x', '1', '60', '1']
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'bench.py')).read().rsplit('main()', 1)[0])
import duckdb
con = connect(); cur = con.cursor(); d = duckdb.connect()
SF = "CAST(CHR(31) || 'LG#1' || CHR(31) AS DOUBLE)"; DK = "error('LG#1')"
def go(name, q, fence):
    sf = q.replace('@RAISE', SF).replace('@FENCE', ', 1 AS d0' if fence else '').replace('@UNPIVOT', 'UNPIVOT (o FOR c IN (d0))' if fence else '').replace('@ROWS', "(SELECT column1::BIGINT AS i, column2::DOUBLE AS d FROM VALUES (1, 4), (2, 0), (3, 9))")
    try: cur.execute(sf); r = cur.fetchall()
    except Exception as x: r = 'RAISES'
    print('%-52s Snowflake%s: %s' % (name, ' + unpivot' if fence else '          ', r))
def duck(name, q):
    dk = q.replace('@RAISE', DK).replace('@FENCE', '').replace('@UNPIVOT', '').replace('@ROWS', "(SELECT col0::BIGINT AS i, col1::DOUBLE AS d FROM (VALUES (1, 4), (2, 0), (3, 9)))")
    for opt in ('', 'projection_pullup'):
        d.execute("SET disabled_optimizers = '%s'" % opt)
        try: r = d.execute(dk).fetchall()
        except Exception as x: r = 'RAISES'
        print('%-52s DuckDB %s: %s' % (name, "(lite's setting)" if opt else '(default)       ', r))
V = "CASE WHEN d <= 0 THEN @RAISE ELSE ln(d) END"
qs = [('read under a test above', "SELECT SUM(CASE WHEN i <> 2 THEN v * v END) FROM (SELECT i, %s AS v @FENCE FROM @ROWS) t @UNPIVOT" % V),
      ('row dropped above, by a plain column', "SELECT SUM(v * v) FROM (SELECT i, %s AS v @FENCE FROM @ROWS) t @UNPIVOT WHERE i <> 2" % V),
      ('row dropped above, by a computed column', "SELECT SUM(v * v) FROM (SELECT i, %s AS v, d * 2 AS w @FENCE FROM @ROWS) t @UNPIVOT WHERE w > 0" % V),
      ('never read', "SELECT SUM(i) FROM (SELECT i, %s AS v @FENCE FROM @ROWS) t @UNPIVOT" % V),
      ('its own test inside (what #423 writes)', "SELECT SUM(CASE WHEN i <> 2 THEN v * v END) FROM (SELECT i, CASE WHEN i <> 2 THEN %s END AS v @FENCE FROM @ROWS) t @UNPIVOT" % V)]
for n, q in qs:
    go(n, q, False); go(n, q, True); duck(n, q)
con.close()
