"""EXPLAIN each file on Snowflake (compiles, runs nothing) and print the compile time. Several sessions at once.
usage: bench.py ROUNDS LIMIT_SECONDS THREADS file..."""
import sys, os, re, time, uuid, threading, queue, json
import snowflake.connector
props = {}
for line in open(os.path.expanduser('~/.legendlite/cloud-snowflake.properties')):
    line = line.strip()
    if line and not line.startswith('#') and '=' in line:
        k, v = line.split('=', 1); props[k.strip()] = v.strip().replace('\\:', ':').replace('\\=', '=')
host = re.match(r'jdbc:snowflake://([^/?]+)', props['snowflake.url']).group(1)
m = re.search(r'role=([^&]+)', props['snowflake.url'])
def connect():
    a = dict(host=host, account=host.split('.snowflakecomputing.com')[0], user=props['snowflake.property.user'],
             private_key_file=props['snowflake.property.private_key_file'],
             private_key_file_pwd=props.get('snowflake.property.private_key_file_pwd'),
             warehouse=props['snowflake.warehouse'], database=props['snowflake.database'],
             session_parameters={'USE_CACHED_RESULT': False, 'QUERY_TAG': 'lite once-per-row check',
                                 'STATEMENT_TIMEOUT_IN_SECONDS': int(sys.argv[2])})
    if m: a['role'] = m.group(1)
    return snowflake.connector.connect(**a)
def main():
    rounds, limit, threads, files = int(sys.argv[1]), int(sys.argv[2]), int(sys.argv[3]), sys.argv[4:]
    run = os.environ.get('RUN') == '1'
    q = queue.Queue()
    for r in range(rounds):
        for f in files: q.put(f)
    res = {f: [] for f in files}; note = {}; lock = threading.Lock()
    def work():
        con = connect(); cur = con.cursor()
        while True:
            try: f = q.get_nowait()
            except queue.Empty: break
            sql = open(f).read().replace('"ONE"', '(SELECT 1 AS "x")')
            if note.get(f, '').startswith('TIMEOUT'): continue
            t0 = time.time()
            try:
                cur.execute(('' if run else 'EXPLAIN USING TEXT ') + sql); qid = cur.sfqid
                rows = cur.fetchall()
                cur.execute("SELECT COMPILATION_TIME, EXECUTION_TIME FROM TABLE(INFORMATION_SCHEMA.QUERY_HISTORY_BY_SESSION(RESULT_LIMIT => 50)) WHERE QUERY_ID = %s", (qid,))
                c = cur.fetchone()
                with lock:
                    res[f].append((c[0], c[1]))
                    if run: note[f] = ' '.join(repr(v) for v in rows[0])[:200]
                    else: open(f + '.plan', 'w').write('\n'.join(str(r[0]) for r in rows))
            except Exception as x:
                with lock:
                    s = str(x).replace('\n', ' ')
                    note[f] = ('TIMEOUT ' if 'timeout' in s.lower() else 'ERROR ') + s[:260]
        con.close()
    ts = [threading.Thread(target=work) for _ in range(min(threads, q.qsize()))]
    [t.start() for t in ts]; [t.join() for t in ts]
    for f in files:
        t = sorted(c for c, e in res[f])
        print('%-58s %7d chars  compile %s ms%s  %s' % (os.path.basename(f), len(open(f).read()), '%6d' % t[0] if t else '     -',
              (' (of ' + ','.join(map(str, t)) + ')' if len(t) > 1 else '') + (' ran %s' % min(e for c, e in res[f]) if run and t else ''), note.get(f, '')), flush=True)
main()
