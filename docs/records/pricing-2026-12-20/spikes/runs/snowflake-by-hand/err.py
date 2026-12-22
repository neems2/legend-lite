import sys, os, re
sys.argv = ['x', '1', '60', '1']
src = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'bench.py')).read().rsplit('main()', 1)[0]
exec(src)
con = connect(); cur = con.cursor()
US = '\x1f'; MARK = '\x1c'
RAISE = "CAST(CHR(31) || ('" + MARK + "LG#1') || CHR(31) AS DOUBLE)"
def go(name, s, explain=False):
    try:
        cur.execute(s); r = cur.fetchall()
        if explain:
            t = '\n'.join(str(x[0]) for x in r)
            print('PLAN ', name, '->', [l.strip()[:170] for l in t.split('\n') if 'Filter' in l or 'TableScan' in l or 'partitionsAssigned' in l or 'Unpivot' in l][:8])
        else: print('OK   ', name, '->', [tuple(x) for x in r][:4])
    except Exception as x:
        print('RAISE', name, '->', getattr(x, 'errno', None), getattr(x, 'sqlstate', None), re.sub(r'\(request_id.*?\)', '', getattr(x, 'raw_msg', None) or str(x)).strip()[:200].replace(US, '<US>').replace(MARK, '<MARK>'))
rows = "(SELECT column1::BIGINT AS i, column2::DOUBLE AS d FROM VALUES (1, 4), (2, 0), (3, 9))"
chk = "CASE WHEN d <= 0 THEN %s ELSE ln(d) END" % RAISE
go('check raises, no unpivot        ', "SELECT SUM(v) FROM (SELECT i, %s AS v FROM %s)" % (chk, rows))
go('check raises, through unpivot   ', "SELECT SUM(v) FROM (SELECT i, %s AS v0 FROM %s) UNPIVOT INCLUDE NULLS (v FOR c IN (v0))" % (chk, rows))
go('row dropped above, no unpivot   ', "SELECT SUM(v) FROM (SELECT i, %s AS v FROM %s) WHERE i <> 2" % (chk, rows))
go('row dropped above, unpivot      ', "SELECT SUM(v) FROM (SELECT i, %s AS v0 FROM %s) UNPIVOT INCLUDE NULLS (v FOR c IN (v0)) WHERE i <> 2" % (chk, rows))
go('row dropped by own test, none   ', "SELECT SUM(CASE WHEN i <> 2 THEN v * v END) FROM (SELECT i, %s AS v FROM %s)" % (chk, rows))
go('row dropped by own test, unpivot', "SELECT SUM(CASE WHEN i <> 2 THEN v * v END) FROM (SELECT i, %s AS v0 FROM %s) UNPIVOT INCLUDE NULLS (v FOR c IN (v0))" % (chk, rows))
go('-0.0 through unpivot            ', "SELECT atan2(v, -1), atan2(w, -1) FROM (SELECT -1::DOUBLE * x::DOUBLE AS v0, -1::DOUBLE * x::DOUBLE AS w FROM (SELECT column1 AS x FROM VALUES (0))) UNPIVOT INCLUDE NULLS (v FOR c IN (v0))")
T = 'SNOWFLAKE_SAMPLE_DATA.TPCH_SF1.LINEITEM'
go('sample data there?', "SELECT COUNT(*) FROM " + T)
for nm, q in [('filter, plain  ', "SELECT SUM(v * v) FROM (SELECT l_orderkey, l_extendedprice::DOUBLE * 2 AS v FROM %s) WHERE l_orderkey = 7" % T),
              ('filter, unpivot', "SELECT SUM(v * v) FROM (SELECT l_orderkey, l_extendedprice::DOUBLE * 2 AS v0 FROM %s) UNPIVOT INCLUDE NULLS (v FOR c IN (v0)) WHERE l_orderkey = 7" % T),
              ('join, unpivot  ', "SELECT SUM(v * v) FROM (SELECT l_orderkey, l_extendedprice::DOUBLE * 2 AS v0 FROM %s) UNPIVOT INCLUDE NULLS (v FOR c IN (v0)) u JOIN (SELECT 7 AS k) j ON j.k = u.l_orderkey" % T)]:
    go(nm, 'EXPLAIN USING TEXT ' + q, True)
con.close()
