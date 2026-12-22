"""Each element wrapped by ARRAYS_ZIP (no lambda) against by position, TRANSFORM's wrapping and plain: exactness on awkward lists, then speed."""
import sys, time, uuid, threading, re
sys.argv = ['x', '1', '60', '1']
g = {}; exec(open('/tmp/claude-0/s/192911261376/scratchpad/probe/sfb/bench.py').read().rsplit('main()', 1)[0], g)
schema = 'LITE_WS_SHORT_' + uuid.uuid4().hex[:10].upper()
con = g['connect'](); cur = con.cursor(); cur.execute('CREATE TRANSIENT SCHEMA ' + schema); cur.execute('USE SCHEMA ' + schema); cur.execute('ALTER SESSION SET USE_CACHED_RESULT = FALSE')
def forms(xs, outer=''):
    return {'by position': (f'ARRAY_GENERATE_RANGE(0, ARRAY_SIZE({xs}))', f'GET({xs}, u.INDEX)'),
            'TRANSFORM': (f'TRANSFORM({xs}, "x" VARIANT -> ARRAY_CONSTRUCT("x"))', 'GET(u.VALUE, 0)'),
            'ARRAYS_ZIP': (f'ARRAYS_ZIP({xs})', "GET(u.VALUE, '$1')")}
lists = {'undefined and JSON null': "ARRAY_CONSTRUCT(1, NULL, PARSE_JSON('null'), 3)", 'only NULL': 'ARRAY_CONSTRUCT(NULL)', 'empty': 'ARRAY_CONSTRUCT()', 'the NULL list': 'CAST(NULL AS ARRAY)',
         'lists and objects': "ARRAY_CONSTRUCT(ARRAY_CONSTRUCT(1, NULL), OBJECT_CONSTRUCT_KEEP_NULL('a', NULL), PARSE_JSON('{\"$1\": 5}'))",
         'text': "ARRAY_CONSTRUCT('a', '', 'null', '\"q\"')", 'floats': "ARRAY_CONSTRUCT(CAST('NaN' AS DOUBLE), CAST(0.1 AS DOUBLE), CAST('inf' AS DOUBLE), 1.50)",
         'dates and times': "ARRAY_CONSTRUCT(TO_DATE('2024-01-30'), TO_TIMESTAMP_NTZ('2024-01-30 10:00:00.123456'), TO_TIME('10:00:01'))", 'booleans': 'ARRAY_CONSTRUCT(TRUE, FALSE)',
         'a stored one, sparse': "AS_ARRAY(PARSE_JSON('[1,,3,null,\"x\",[2],{\"b\":1}]'))", 'a VARIANT': "PARSE_JSON('[1,null,2]')", 'big numbers': 'ARRAY_CONSTRUCT(12345678901234567890123456789012345678, -1.234567890123456789)'}
try:
    for name, xs in lists.items():
        for outer in ('', ', OUTER => TRUE'):
            got = {}
            for f, (inp, read) in forms(xs).items():
                try: cur.execute(f'SELECT TYPEOF({read}), {read} IS NULL, CAST({read} AS VARCHAR), IS_DATE({read}), u.INDEX IS NULL FROM (SELECT 1 AS a) t CROSS JOIN LATERAL FLATTEN(INPUT => {inp}{outer}) u ORDER BY u.INDEX'); got[f] = cur.fetchall()
                except Exception as x: got[f] = re.sub(r'\s+', ' ', str(x))[-150:]
            print('%-24s %-7s %s' % (name, 'kept' if outer else 'dropped', 'all the same' if got['TRANSFORM'] == got['by position'] == got['ARRAYS_ZIP'] else '\n  '.join(['DIFFERENT'] + ['%s: %s' % i for i in got.items()])), flush=True)
    out = {}
    def one(n):
        k = g['connect'](); c = k.cursor(); c.execute('USE SCHEMA ' + schema); c.execute('ALTER SESSION SET USE_CACHED_RESULT = FALSE')
        c.execute(f'CREATE TABLE J{n} AS SELECT id, TO_VARIANT(ARRAY_AGG(e) WITHIN GROUP (ORDER BY e)) AS doc FROM (SELECT FLOOR(s / {n}) AS id, s AS e FROM (SELECT ROW_NUMBER() OVER (ORDER BY 1) - 1 AS s FROM TABLE(GENERATOR(ROWCOUNT => 500000)))) GROUP BY id'); out[n] = c
    ts = [threading.Thread(target=one, args=(n,)) for n in (2, 5, 20, 100, 1000)]; [t.start() for t in ts]; [t.join() for t in ts]
    for n in sorted(out):
        c = out[n]; r = []; vals = set()
        fs = forms('AS_ARRAY(j.doc)'); fs['plain'] = ('AS_ARRAY(j.doc)', 'u.VALUE')
        for f, (inp, read) in fs.items():
            best = 99
            for _ in range(4): t = time.time(); c.execute(f'SELECT SUM(CAST({read} AS BIGINT)), COUNT(*) FROM J{n} j CROSS JOIN LATERAL FLATTEN(INPUT => {inp}) u'); v = c.fetchall(); best = min(best, time.time() - t)
            vals.add(str(v)); r.append('%s %.2f s' % (f, best))
        print('%7d rows of %4d: %s%s' % (500000 // n, n, ', '.join(r), '' if len(vals) == 1 else '  DIFFERENT'), flush=True)
finally: cur.execute('DROP SCHEMA ' + schema + ' CASCADE'); print('dropped', schema)
