"""The scenarios' last step: 15 columns turned into rows by 15 reads of a part (as lite writes it), or by one. Compile (EXPLAIN, the small book), least of 3, and the answers."""
import sys, os, re, uuid, time, threading
sys.argv = ['x', '1', '200', '1']
S = '/tmp/claude-0/s/192911261376/scratchpad'
exec(open(S + '/probe/sfb/bench.py').read().rsplit('main()', 1)[0])
exec(open(S + '/better/stored_calendar.py').read().split('def closing', 1)[1].join(['def closing', '']).split('TOTAL =')[0])
stm = [s.strip().rstrip(';') for s in open(f'{S}/probe/sfb/jv/hand/setup_par.sql').read().split(';\n') if s.strip().rstrip(';').strip()]
q = open(f'{S}/better/snow2/scenarios.sql').read(); ps, rest = parts(q)
w = 'WITH ' + ', '.join('"%s" AS (%s)' % p for p in ps); end = '''JOIN (SELECT DISTINCT "sid" AS "s2" FROM "SCEN") AS s ON r."sid" = s."s2" ORDER BY 1, 2'''
cols = ', '.join('"v%d"' % i for i in range(15))
forms = {'15 reads': q,
  'one read, UNPIVOT': w + f''' SELECT r."sid", r."trade", r."npv" FROM (SELECT "sb" * 15 + CAST(SUBSTR("c", 2) AS INT) AS "sid", "trade", "npv" FROM "__let13" UNPIVOT INCLUDE NULLS ("npv" FOR "c" IN ({cols}))) AS r ''' + end,
  'one read, a list': w + f''' SELECT r."sid", r."trade", r."npv" FROM (SELECT a."sb" * 15 + u.INDEX AS "sid", a."trade", CAST(GET(ARRAY_CONSTRUCT({cols}), u.INDEX) AS DOUBLE) AS "npv" FROM "__let13" AS a CROSS JOIN LATERAL FLATTEN(INPUT => ARRAY_GENERATE_RANGE(0, 15)) AS u) AS r ''' + end}
print(rest[:700].replace('\n', ' '))
con = connect(); cur = con.cursor(); sc = 'LITE_PROBE_' + uuid.uuid4().hex[:12].upper(); cur.execute('CREATE TRANSIENT SCHEMA ' + sc); cur.execute('USE SCHEMA ' + sc); out = {}
def one(n, f):
    k = connect(); c = k.cursor(); c.execute('USE SCHEMA ' + sc); t = []
    try:
        for i in range(3):
            c.execute('EXPLAIN USING TEXT ' + f); qid = c.sfqid; c.fetchall(); c.execute('SELECT COMPILATION_TIME FROM TABLE(INFORMATION_SCHEMA.QUERY_HISTORY_BY_SESSION(RESULT_LIMIT => 50)) WHERE QUERY_ID = %s', (qid,)); t.append(c.fetchone()[0] / 1000)
        c.execute(f); rows = c.fetchall(); out[n] = (t, rows)
    except Exception as x: out[n] = (t, re.sub(r'\s+', ' ', str(x))[:200])
    k.close()
try:
    for s in stm: cur.execute(s)
    ts = [threading.Thread(target=one, args=i) for i in forms.items()]; [t.start() for t in ts]; [t.join() for t in ts]
    base = out['15 reads'][1]
    for n in forms:
        t, r = out[n]; print('%-20s compile %s   %s' % (n, ', '.join('%.1f' % x for x in t), r if isinstance(r, str) else '%d rows, largest difference %.1e' % (len(r), max(abs(x[2] - y[2]) / max(1.0, abs(y[2])) for x, y in zip(sorted(r), sorted(base))) if len(r) == len(base) else -1)))
finally: cur.execute('DROP SCHEMA ' + sc + ' CASCADE'); print('dropped', sc); con.close()
