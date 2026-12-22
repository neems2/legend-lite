"""EXPLAIN small statements on Snowflake: the partitions each scan is given, and the plan's steps."""
import sys, os, json
stmts = sys.argv[1:]
sys.argv = ['x', '1', '60', '1']
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'bench.py')).read().rsplit('main()', 1)[0])
con = connect(); cur = con.cursor()
cur.execute("SHOW DATABASES"); print('databases', [r[1] for r in cur.fetchall()][:20])
for s in stmts:
    try:
        cur.execute('EXPLAIN USING JSON ' + s); p = json.loads(cur.fetchone()[0])
        g = p['GlobalStats']; print('\n', s[:200].replace('\n', ' ')); print(' partitions', g.get('partitionsAssigned'), 'of', g.get('partitionsTotal'), 'bytes', g.get('bytesAssigned'))
        for o in p['Operations'][0]:
            print('  ', o['id'], o['operation'], [str(e)[:110] for e in o.get('expressions', [])][:4], o.get('objects', ''))
    except Exception as x:
        print('RAISE', s[:120], str(x)[:200])
con.close()
