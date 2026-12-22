"""lists.py: each list program as lite writes it before (old) and after (new), on Snowflake and BigQuery: same rows, and the time of each.
Programs of json/ run over small documents with the awkward values; programs of roots/ answer lists of 100,000."""
import os, sys, re, time, json, threading, uuid
HERE = '/tmp/claude-0/s/192911261376/scratchpad/better'
OBJ = {1: '[{"a":1},{"a":2},{"b":3},null,{"a":null}]', 2: '[]', 3: None, 4: 'null', 5: '{"a":1}', 6: '[[1,2],{"a":7}]', 7: '[null]', 8: '[1,"x",{"a":9}]'}
INT = {1: '[1,2,null,3]', 2: '[]', 3: None, 4: 'null', 5: '7', 6: '[null]', 7: '[5,4,4,9]', 8: '[null,null,1]'}
small = [('flat', OBJ), ('ints', INT), ('rows', INT), ('empties', INT), ('texts', INT), ('pairs', INT), ('sorted', INT)]
extra = [x for x in sys.argv[1:]]
DIR = 'json'
if extra: DIR, small, = extra[0], [(x, INT) for x in extra[1:]]
long = [] if extra else ['root_range', 'root_step', 'root_map', 'root_rows', 'lat_step', 'lat_map']
def ordered(t): return True
def tell(db, name, old, new):
    (a, ta), (b, tb) = old, new
    if isinstance(a, list) and isinstance(b, list):
        v = 'same rows, same order' if a == b else 'same rows, ANOTHER ORDER' if sorted(map(repr, a)) == sorted(map(repr, b)) else 'DIFFERENT ROWS\n   old %s\n   new %s' % (a[:12], b[:12])
        v += ' (%d rows)' % len(a)
    elif isinstance(b, list): v = 'new answers (%d rows, %s ... %s); old: %s' % (len(b), b[0], b[-1], a)
    else: v = 'NEW FAILS: %s; old: %s' % (b, a if isinstance(a, str) else '%d rows' % len(a))
    print('%-9s %-11s before %6.1f s, after %5.1f s: %s' % (db, name, ta, tb, v), flush=True)
def snow():
    sys.argv = ['x', '1', '60', '1']
    g = {}; exec(open('/tmp/claude-0/s/192911261376/scratchpad/probe/sfb/bench.py').read().rsplit('main()', 1)[0], g)
    schema = 'LITE_WS_LISTS_' + uuid.uuid4().hex[:10].upper()
    con = g['connect'](); cur = con.cursor(); cur.execute('CREATE TRANSIENT SCHEMA ' + schema); cur.execute('USE SCHEMA ' + schema)
    cur.execute("ALTER SESSION SET USE_CACHED_RESULT = FALSE")
    def run(c, path):
        t = time.time()
        try: c.execute(open(path).read()); r = [tuple(re.sub(r'\s+', '', x) if isinstance(x, str) else x for x in w) for w in c.fetchall()]
        except Exception as x: r = re.sub(r'\s+', ' ', str(x))[-160:]
        return r, time.time() - t
    try:
        cur.execute('CREATE TABLE "ONE" ("X" INTEGER)'); cur.execute('INSERT INTO "ONE" VALUES (1)')
        def fill(docs):
            cur.execute('CREATE OR REPLACE TABLE "J" ("ID" INTEGER, "DOC" VARIANT)')
            cur.execute('INSERT INTO "J" ' + ' UNION ALL '.join('SELECT %d, %s' % (k, 'NULL' if v is None else "PARSE_JSON('%s')" % v) for k, v in docs.items()))
        last = None
        for n, docs in small:
            if docs is not last: fill(docs); last = docs
            if not os.path.exists(f'{HERE}/{DIR}/Snowflake-new/{n}.sql'): continue
            tell('Snowflake', n, run(cur, f'{HERE}/{DIR}/Snowflake-old/{n}.sql'), run(cur, f'{HERE}/{DIR}/Snowflake-new/{n}.sql'))
        def one(n):
            k = g['connect'](); c = k.cursor(); c.execute('USE SCHEMA ' + schema); c.execute("ALTER SESSION SET USE_CACHED_RESULT = FALSE")
            tell('Snowflake', n, run(c, f'{HERE}/roots/Snowflake-old/{n}.sql'), run(c, f'{HERE}/roots/Snowflake-new/{n}.sql')); k.close()
        ts = [threading.Thread(target=one, args=(n,)) for n in long]; [t.start() for t in ts]; [t.join() for t in ts]
    finally: cur.execute('DROP SCHEMA ' + schema + ' CASCADE'); print('Snowflake: dropped my schema', flush=True); con.close()
def bq():
    from google.oauth2 import service_account
    from google.auth.transport.requests import AuthorizedSession
    key = os.path.expanduser('~/.legendlite/bigquery-sa.json'); project = json.load(open(key))['project_id']
    api = 'https://bigquery.googleapis.com/bigquery/v2/projects/%s' % project
    def session(): return AuthorizedSession(service_account.Credentials.from_service_account_file(key, scopes=['https://www.googleapis.com/auth/bigquery']))
    s = session(); ds = 'lite_ws_rangecheck_' + uuid.uuid4().hex[:10]
    def q(s, text, wait=60000):
        t = time.time()
        r = s.post(api + '/queries', json={'query': text, 'useLegacySql': False, 'useQueryCache': False, 'timeoutMs': wait, 'jobTimeoutMs': str(wait), 'maxResults': 200000, 'defaultDataset': {'projectId': project, 'datasetId': ds}}).json()
        if 'error' in r: return re.sub(r'\s+', ' ', r['error']['message'])[:160], time.time() - t
        if not r.get('jobComplete'): return 'not finished', time.time() - t
        rows = r.get('rows', []); tok = r.get('pageToken'); job = r['jobReference']
        while tok:
            p = s.get(api + '/queries/' + job['jobId'], params={'pageToken': tok, 'location': job.get('location', 'US'), 'maxResults': 200000}).json(); rows += p.get('rows', []); tok = p.get('pageToken')
        return [tuple(json.dumps(c['v']) for c in w['f']) for w in rows], time.time() - t
    r = s.post(api + '/datasets', json={'datasetReference': {'projectId': project, 'datasetId': ds}, 'defaultTableExpirationMs': '3600000'}); assert r.ok, r.text
    try:
        print('BigQuery ', q(s, 'CREATE TABLE one (x INT64) AS SELECT 1')[0], flush=True)
        def fill(docs): return q(s, 'CREATE OR REPLACE TABLE J (ID INT64, DOC JSON) AS ' + ' UNION ALL '.join('SELECT %d, %s' % (k, 'CAST(NULL AS JSON)' if v is None else "JSON '%s'" % v) for k, v in docs.items()))
        last = None
        for n, docs in small:
            if docs is not last: fill(docs); last = docs
            if not os.path.exists(f'{HERE}/{DIR}/BigQuery-new/{n}.sql'): continue
            tell('BigQuery', n, q(s, open(f'{HERE}/{DIR}/BigQuery-old/{n}.sql').read()), q(s, open(f'{HERE}/{DIR}/BigQuery-new/{n}.sql').read()))
        def one(n):
            k = session(); tell('BigQuery', n, q(k, open(f'{HERE}/roots/BigQuery-old/{n}.sql').read(), 50000), q(k, open(f'{HERE}/roots/BigQuery-new/{n}.sql').read(), 50000))
        ts = [threading.Thread(target=one, args=(n,)) for n in long]; [t.start() for t in ts]; [t.join() for t in ts]
    finally: print('BigQuery: dropped my dataset', s.delete(f'{api}/datasets/{ds}?deleteContents=true').status_code, flush=True)
a, b = threading.Thread(target=snow), threading.Thread(target=bq); a.start(); b.start(); a.join(); b.join()
