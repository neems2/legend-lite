"""stored_calendar.py ROUNDS program...: each better program on Snowflake over 100,002 swaps as lite writes it, and with the calendars' days read from a table
made once (version 1's PR_CALENDAR_DAY) in place of the parts that build them. Rows counted and summed; compile and run from Snowflake's own history."""
import sys, os, re, uuid, time
rounds, names = int(sys.argv[1]), sys.argv[2:]
sys.argv = ['x', '1', '200', '1']
S = '/tmp/claude-0/s/192911261376/scratchpad'
exec(open(S + '/probe/sfb/bench.py').read().rsplit('main()', 1)[0])
stm = [s.strip().rstrip(';') for s in open(f'{S}/probe/sfb/jv/hand/setup_big.sql').read().split(';\n') if s.strip().rstrip(';').strip()]
def closing(t, i):
    d = 0; q = None
    while True:
        c = t[i]
        if q:
            if c == q: q = None
        elif c in '\'"': q = c
        elif c == '(': d += 1
        elif c == ')':
            d -= 1
            if d == 0: return i + 1
        i += 1
def parts(t):
    i = 5; ps = []
    while True:
        m = re.match(r'"(\w+)" AS \(', t[i:]); j = closing(t, i + m.end() - 1); ps.append((m[1], t[i + m.end():j - 1]))
        if t[j:j + 2] == ', ': i = j + 2
        else: return ps, t[j:]
TOTAL = {'swaps': 'SUM("npv")', 'scenarios': 'SUM("npv")', 'deltas': None}
con = connect(); cur = con.cursor(); sc = 'LITE_PROBE_' + uuid.uuid4().hex[:12].upper(); cur.execute('CREATE TRANSIENT SCHEMA ' + sc); cur.execute('USE SCHEMA ' + sc)
def go(label, q, n):
    t = time.time()
    try:
        cur.execute(q); qid = cur.sfqid; r = cur.fetchall()
        cur.execute('SELECT COMPILATION_TIME, EXECUTION_TIME FROM TABLE(INFORMATION_SCHEMA.QUERY_HISTORY_BY_SESSION(RESULT_LIMIT => 50)) WHERE QUERY_ID = %s', (qid,)); a, e = cur.fetchone()
        print('%-10s %-26s compile %5.1f s, run %5.1f s   %s' % (n, label, a / 1000, e / 1000, r[0]), flush=True)
    except Exception as x: print('%-10s %-26s after %.0f s: %s' % (n, label, time.time() - t, re.sub(r'\s+', ' ', str(x))[:200]), flush=True)
try:
    for s in stm: cur.execute(s)
    ps, _ = parts(open(f'{S}/better/snow2/swaps.sql').read()); cal = 'WITH ' + ', '.join('"%s" AS (%s)' % p for p in ps[:3])
    t = time.time(); cur.execute(f'CREATE TABLE CALDAY AS {cal} SELECT * FROM "__let2"'); cur.execute(f'CREATE TABLE BIZDAY AS {cal} SELECT * FROM "__let1"'); print('the two calendar tables, made in %.1f s' % (time.time() - t), flush=True)
    for r in range(rounds):
        for n in names:
            q = open(f'{S}/better/snow2/{n}.sql').read(); m = re.findall(r'AS "(\w+)"', q[q.rfind('\n)') if n == 'scenarios' else 0:])
            wrap = lambda q: 'SELECT COUNT(*)%s FROM (%s) AS x' % (', SUM(ABS("npv"))' if n != 'deltas' else '', q)
            go('as lite writes it', wrap(q), n)
            ps, rest = parts(q); assert [p for p, b in ps[:3]] == ['__let0', '__let1', '__let2']
            q2 = 'WITH ' + ', '.join('"%s" AS (%s)' % p for p in ps[3:]) + rest
            assert '"__let0"' not in q2
            go('the calendars in a table', wrap(q2.replace('"__let2"', 'CALDAY').replace('"__let1"', 'BIZDAY')), n)
finally: cur.execute('DROP SCHEMA ' + sc + ' CASCADE'); print('dropped', sc); con.close()
