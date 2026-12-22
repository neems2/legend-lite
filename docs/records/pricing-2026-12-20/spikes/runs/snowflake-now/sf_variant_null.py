"""A list held in a VARIANT, each kind of absence: by position against each element in a list of its own, keeping the row and not."""
import sys, re
sys.argv = ['x', '1', '60', '1']
g = {}; exec(open('/tmp/claude-0/s/192911261376/scratchpad/probe/sfb/bench.py').read().rsplit('main()', 1)[0], g)
con = g['connect'](); cur = con.cursor()
rows = """SELECT 1 AS id, OBJECT_CONSTRUCT_KEEP_NULL('n', ARRAY_CONSTRUCT(1, NULL, 3)) AS o UNION ALL SELECT 2, OBJECT_CONSTRUCT_KEEP_NULL('n', NULL)
 UNION ALL SELECT 3, OBJECT_CONSTRUCT_KEEP_NULL() UNION ALL SELECT 4, NULL UNION ALL SELECT 5, OBJECT_CONSTRUCT_KEEP_NULL('n', ARRAY_CONSTRUCT())
 UNION ALL SELECT 6, OBJECT_CONSTRUCT_KEEP_NULL('n', ARRAY_CONSTRUCT(NULL)) UNION ALL SELECT 7, PARSE_JSON('{"n":[null,2]}') UNION ALL SELECT 8, PARSE_JSON('{"n":null}')"""
for name, xs in (('VARIANT', "GET(t.o, 'n')"), ('as ARRAY', "CAST(GET(t.o, 'n') AS ARRAY)"), ('AS_ARRAY', "AS_ARRAY(GET(t.o, 'n'))")):
    for outer in ('', ', OUTER => TRUE'):
        got = []
        for sql in (f'SELECT t.id, GET({xs}, u.INDEX) AS e, e IS NULL FROM ({rows}) t CROSS JOIN LATERAL FLATTEN(INPUT => ARRAY_GENERATE_RANGE(0, ARRAY_SIZE({xs})){outer}) u ORDER BY 1, u.INDEX',
                    f'SELECT t.id, GET(u.VALUE, 0) AS e, e IS NULL FROM ({rows}) t CROSS JOIN LATERAL FLATTEN(INPUT => TRANSFORM({xs}, "x" VARIANT -> ARRAY_CONSTRUCT("x")){outer}) u ORDER BY 1, u.INDEX'):
            try: cur.execute(sql); got.append(cur.fetchall())
            except Exception as x: got.append(re.sub(r'\s+', ' ', str(x))[-200:])
        print('%-9s %-7s %s' % (name, 'kept' if outer else 'dropped', 'the same %d rows' % len(got[0]) if got[0] == got[1] else 'DIFFERENT\n  by position %s\n  itself      %s' % tuple(got)))
con.close()
