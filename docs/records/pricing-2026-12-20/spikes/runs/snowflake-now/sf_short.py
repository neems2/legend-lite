"""Short stored arrays, 500,000 elements in all: by position, against each element in a list of its own. Best of 3 runs each."""
import sys, time, uuid, threading
sys.argv = ['x', '1', '60', '1']
g = {}; exec(open('/tmp/claude-0/s/192911261376/scratchpad/probe/sfb/bench.py').read().rsplit('main()', 1)[0], g)
schema = 'LITE_WS_SHORT_' + uuid.uuid4().hex[:10].upper()
con = g['connect'](); cur = con.cursor(); cur.execute('CREATE TRANSIENT SCHEMA ' + schema); cur.execute('USE SCHEMA ' + schema); cur.execute('ALTER SESSION SET USE_CACHED_RESULT = FALSE')
out = {}
def one(n):
    k = g['connect'](); c = k.cursor(); c.execute('USE SCHEMA ' + schema); c.execute('ALTER SESSION SET USE_CACHED_RESULT = FALSE')
    c.execute(f'CREATE TABLE J{n} AS SELECT id, TO_VARIANT(ARRAY_AGG(e) WITHIN GROUP (ORDER BY e)) AS doc FROM (SELECT FLOOR(s / {n}) AS id, s AS e FROM (SELECT ROW_NUMBER() OVER (ORDER BY 1) - 1 AS s FROM TABLE(GENERATOR(ROWCOUNT => 500000)))) GROUP BY id')
    out[n] = c
try:
    ts = [threading.Thread(target=one, args=(n,)) for n in (2, 5, 10, 20, 50, 100, 1000)]; [t.start() for t in ts]; [t.join() for t in ts]
    for n in sorted(out):
        c = out[n]; r = []
        for sql in (f'SELECT SUM(CAST(GET(AS_ARRAY(j.doc), u.INDEX) AS BIGINT)), COUNT(*) FROM J{n} j CROSS JOIN LATERAL FLATTEN(INPUT => ARRAY_GENERATE_RANGE(0, ARRAY_SIZE(AS_ARRAY(j.doc)))) u',
                    f'SELECT SUM(CAST(GET(u.VALUE, 0) AS BIGINT)), COUNT(*) FROM J{n} j CROSS JOIN LATERAL FLATTEN(INPUT => TRANSFORM(AS_ARRAY(j.doc), "x" VARIANT -> ARRAY_CONSTRUCT("x"))) u',
                    f'SELECT SUM(CAST(u.VALUE AS BIGINT)), COUNT(*) FROM J{n} j CROSS JOIN LATERAL FLATTEN(INPUT => AS_ARRAY(j.doc)) u'):
            best = 99
            for _ in range(3): t = time.time(); c.execute(sql); v = c.fetchall(); best = min(best, time.time() - t)
            r.append((best, v))
        print('%7d rows of %4d: by position %.2f s, in a list of its own %.2f s, plain %.2f s%s' % (500000 // n, n, r[0][0], r[1][0], r[2][0], '' if r[0][1] == r[1][1] == r[2][1] else '  DIFFERENT'), flush=True)
finally: cur.execute('DROP SCHEMA ' + schema + ' CASCADE'); print('dropped', schema)
