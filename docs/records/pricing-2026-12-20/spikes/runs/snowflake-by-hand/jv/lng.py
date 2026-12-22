"""Print the structure table (S1 of the final form) for one curve, by knot."""
import sys, os, uuid, re
sys.argv = ['x', '1', '100', '1', 'all/setup.sql', 'none', '--']
here = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
exec(open(os.path.join(here, 'bench.py')).read().rsplit('main()', 1)[0])
con = connect(); cur = con.cursor(); schema = 'LITE_PROBE_' + uuid.uuid4().hex[:12].upper(); cur.execute('CREATE SCHEMA "%s"' % schema)
try:
    cur.execute('USE SCHEMA "%s"' % schema)
    for s in open(os.path.join(here, 'all/setup.sql')).read().split(';\n'):
        if s.strip().rstrip(';').strip(): cur.execute(s.strip().rstrip(';'))
    cur.execute(open(os.path.join(here, 'jv/hand/boot/final_tmp.sql')).read().split('\n--;;\n')[0])
    cur.execute('SELECT "curve", "part", "k", COUNT(*), LISTAGG(DISTINCT "rl", \',\') FROM "S1" GROUP BY 1, 2, 3 ORDER BY 1, 2, 3')
    for r in cur.fetchall(): print(r)
    cur.execute('SELECT * FROM "S1" WHERE "curve" = \'EUR_D\' AND "part" = \'T\' AND "k" IN (1, 2, 3, 8) ORDER BY "k", "j"')
    print([c[0] for c in cur.description])
    for r in cur.fetchall(): print(tuple('%.6g' % x if isinstance(x, float) else x for x in r))
finally:
    cur.execute('DROP SCHEMA IF EXISTS "%s"' % schema); con.close()
