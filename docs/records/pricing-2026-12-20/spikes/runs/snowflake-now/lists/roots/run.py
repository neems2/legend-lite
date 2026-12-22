"""Each wrapped range as lite writes it (its element read at a position) against the list itself exploded, on Snowflake and BigQuery."""
import os, sys, re, time, json, threading
HERE = os.path.dirname(os.path.abspath(__file__))
def closing(t, i):
    """the index after the bracket that closes the one opened at i"""
    d = 0; q = None
    while True:
        c = t[i]
        if q:
            if c == q: q = None
        elif c in '\'"`': q = c
        elif c in '([': d += 1
        elif c in ')]':
            d -= 1
            if d == 0: return i + 1
        i += 1
def itself_snow(t):
    i = t.index('ARRAY_GENERATE_RANGE(0, ARRAY_SIZE('); j = closing(t, i + len('ARRAY_GENERATE_RANGE')); k = i + len('ARRAY_GENERATE_RANGE(0, ARRAY_SIZE')
    xs = t[k + 1:closing(t, k) - 1]
    t = t[:i] + xs + t[j:]
    return re.sub(re.escape('GET(' + xs + ', ') + r'("\w+")\."INDEX"\)', r'\1.VALUE', t)
def itself_bq(t):
    i = t.index('UNNEST(GENERATE_ARRAY(0, IFNULL(ARRAY_LENGTH('); j = closing(t, i + len('UNNEST')); k = i + len('UNNEST(GENERATE_ARRAY(0, IFNULL(ARRAY_LENGTH')
    xs = t[k + 1:closing(t, k) - 1]
    t = t[:i] + 'UNNEST(' + xs + ')' + t[j:]
    return re.sub(re.escape(xs) + r'\[SAFE_OFFSET\((`\w+`)\)\]', r'\1', t)
names = ['root_range', 'root_step', 'root_map', 'root_rows', 'lat_step', 'lat_map']
def whole(t, q): return t if ' AS %ss%s' % (q, q) in t else 'SELECT COUNT(*), SUM(%svalue%s) FROM (%s) AS x' % (q, q, t)
def snow():
    sys.argv = ['x', '1', '60', '1']
    g = {}; exec(open('/tmp/claude-0/s/192911261376/scratchpad/probe/sfb/bench.py').read().rsplit('main()', 1)[0], g)
    def one(n):
        con = g['connect'](); cur = con.cursor(); t = open('%s/Snowflake/%s.sql' % (HERE, n)).read().replace('"ONE"', '(SELECT 1 AS "x")')
        out = []
        for form in (itself_snow(t), t):
            s = time.time()
            try: cur.execute(whole(form, '"')); r = cur.fetchall(); out.append('%6.1f s %s' % (time.time() - s, [str(v) for v in r[0]]))
            except Exception as x: out.append('%6.1f s %s' % (time.time() - s, re.sub(r'\s+', ' ', str(x))[-90:]))
        print('Snowflake %-11s itself %-46s | at a position %s' % (n, out[0], out[1]), flush=True); con.close()
    ts = [threading.Thread(target=one, args=(n,)) for n in names]; [t.start() for t in ts]; [t.join() for t in ts]
def bq():
    from google.oauth2 import service_account
    from google.auth.transport.requests import AuthorizedSession
    key = os.path.expanduser('~/.legendlite/bigquery-sa.json'); project = json.load(open(key))['project_id']
    api = 'https://bigquery.googleapis.com/bigquery/v2/projects/%s' % project
    def one(n):
        s = AuthorizedSession(service_account.Credentials.from_service_account_file(key, scopes=['https://www.googleapis.com/auth/bigquery']))
        t = open('%s/BigQuery/%s.sql' % (HERE, n)).read().replace('`one`', '(SELECT 1 AS `x`)'); out = []
        if 'SAFE_OFFSET' not in t: print('BigQuery  %-11s no list exploded at a position' % n, flush=True); return
        for form in (itself_bq(t), t):
            b = time.time(); r = s.post(api + '/queries', json={'query': whole(form, '`'), 'useLegacySql': False, 'useQueryCache': False, 'timeoutMs': 50000, 'jobTimeoutMs': '50000'}).json()
            if r.get('jobComplete'): out.append('%6.1f s %s' % (time.time() - b, [c['v'] for c in r['rows'][0]['f']]))
            else: out.append('%6.1f s %s' % (time.time() - b, r.get('error', {}).get('message', 'not finished')[:80]))
        print('BigQuery  %-11s itself %-46s | at a position %s' % (n, out[0], out[1]), flush=True)
    ts = [threading.Thread(target=one, args=(n,)) for n in names]; [t.start() for t in ts]; [t.join() for t in ts]
a, b = threading.Thread(target=snow), threading.Thread(target=bq); a.start(); b.start(); a.join(); b.join()
